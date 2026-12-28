package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ChargedProjectilesComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Smooth trajectory preview and landing marker for the projectiles you are about to throw
 * or shoot.
 * <p>
 * The arc is simulated with the same physics the vanilla entities use: each tick applies
 * gravity, air or water drag, and checks block and living-entity collisions along the step.
 * Ender Pearls, Wind Charges and Splash Potions are previewed while held (main hand first),
 * bows while drawn with the real pull speed and charged crossbows with their loaded arrows.
 * The curve and landing ring are drawn in the HUD pass as anti-aliased SDF capsules projected
 * with the live camera matrices, so they stay on target while zooming or changing FOV. A
 * per-tick cache keyed on aim, position and held item keeps the simulation out of idle frames.
 */
public final class TrajectoryPredictorModule extends Module {
    private static final Predicate<Entity> ENTITY_FILTER = entity ->
            entity instanceof LivingEntity living && living.isAlive() && !living.isSpectator();

    private final BooleanSetting enderPearls = addSetting(new BooleanSetting("Ender Pearls", true));
    private final BooleanSetting windCharges = addSetting(new BooleanSetting("Wind Charges", true));
    private final BooleanSetting arrows = addSetting(new BooleanSetting("Arrows", true));
    private final BooleanSetting splashPotions = addSetting(new BooleanSetting("Splash Potions", true));
    private final BooleanSetting landingMarker = addSetting(new BooleanSetting("Landing Marker", true));
    private final SliderSetting maxTicks =
            addSetting(new SliderSetting("Max Ticks", 40.0F, 240.0F, 160.0F, false, 20.0F));

    private Prediction cachedPrediction;
    private Item cacheMain = Items.AIR;
    private Item cacheOff = Items.AIR;
    private Kind cacheKind;
    private float cacheSpeed;
    private float cachePitch;
    private float cacheYaw;
    private double cacheX;
    private double cacheY;
    private double cacheZ;
    private double cacheMoveX;
    private double cacheMoveY;
    private double cacheMoveZ;
    private boolean cacheOnGround;
    private int cacheMaxTicks;

    public TrajectoryPredictorModule() {
        super("Trajectory Predictor", Category.VISUAL,
                "Smooth trajectory arc and landing marker for thrown and shot items.");
    }

    @Override
    public void onDisable() {
        this.cachedPrediction = null;
    }

    @Override
    public void onDisconnect() {
        this.cachedPrediction = null;
    }

    /* --------------------------------------------------------------- render */

    @Override
    public void onRenderHud(DrawContext context) {
        if (mc.player == null || mc.world == null || mc.options.hudHidden
                || mc.player.isSpectator() || mc.currentScreen != null || mc.gameRenderer == null) {
            return;
        }
        if (context.getScaledWindowWidth() <= 0 || context.getScaledWindowHeight() <= 0) {
            return;
        }
        Prediction prediction = predict(mc.player);
        if (prediction == null) {
            return;
        }
        drawPrediction(context, prediction);
    }

    /* ----------------------------------------------------------- prediction */

    private Prediction predict(PlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        ItemStack off = player.getOffHandStack();
        Candidate candidate = selectCandidate(player, main, off);
        if (candidate == null) {
            return null;
        }
        int maxTicks = Math.max(20, Math.round(this.maxTicks.getValue()));
        Vec3d movement = player.getMovement();
        Vec3d start = new Vec3d(player.getX(), player.getEyeY() - 0.1D, player.getZ());
        if (this.cachedPrediction != null && this.cachedPrediction.kind == candidate.kind
                && this.cacheMain == main.getItem() && this.cacheOff == off.getItem()
                && this.cacheSpeed == candidate.speed && this.cachePitch == candidate.pitch
                && this.cacheYaw == player.getYaw() && this.cacheX == start.x
                && this.cacheY == start.y && this.cacheZ == start.z
                && this.cacheMoveX == movement.x && this.cacheMoveY == movement.y
                && this.cacheMoveZ == movement.z && this.cacheOnGround == player.isOnGround()
                && this.cacheMaxTicks == maxTicks) {
            return this.cachedPrediction;
        }

        Vec3d direction = player.getRotationVector(candidate.pitch, player.getYaw());
        if (direction.lengthSquared() < 1.0E-7D) {
            return null;
        }
        direction = direction.normalize();
        Vec3d velocity = direction.multiply(candidate.speed)
                .add(movement.x, player.isOnGround() ? 0.0D : movement.y, movement.z);
        Kind kind = candidate.kind;

        List<Vec3d> points = new ArrayList<>();
        points.add(start);
        Vec3d position = start;
        Vec3d currentVelocity = velocity;
        Vec3d landing = null;
        int bottomY = mc.world.getBottomY() - 16;

        for (int tick = 0; tick < maxTicks; tick++) {
            boolean inWater = !mc.world.getFluidState(BlockPos.ofFloored(position)).isEmpty();
            double drag = inWater ? kind.waterDrag : kind.drag;
            // Vanilla applies gravity first, then drag, then moves along the new velocity.
            currentVelocity = new Vec3d(
                    currentVelocity.x * drag,
                    (currentVelocity.y - kind.gravity) * drag,
                    currentVelocity.z * drag);
            Vec3d next = position.add(currentVelocity);

            BlockHitResult blockHit = mc.world.raycast(new RaycastContext(position, next,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
            HitResult hit = blockHit.getType() == HitResult.Type.MISS ? null : blockHit;
            EntityHitResult entityHit = projectileEntityCollision(player, position, next);
            if (entityHit != null && (hit == null
                    || position.squaredDistanceTo(entityHit.getPos()) < position.squaredDistanceTo(hit.getPos()))) {
                hit = entityHit;
            }
            if (hit != null && hit.getType() != HitResult.Type.MISS) {
                landing = hit.getPos();
                points.add(landing);
                break;
            }
            points.add(next);
            position = next;
            if (position.y < bottomY) {
                break;
            }
        }
        if (points.size() < 2) {
            return null;
        }
        Prediction prediction = new Prediction(kind, points, landing, start);
        this.cachedPrediction = prediction;
        this.cacheMain = main.getItem();
        this.cacheOff = off.getItem();
        this.cacheKind = kind;
        this.cacheSpeed = candidate.speed;
        this.cachePitch = candidate.pitch;
        this.cacheYaw = player.getYaw();
        this.cacheX = start.x;
        this.cacheY = start.y;
        this.cacheZ = start.z;
        this.cacheMoveX = movement.x;
        this.cacheMoveY = movement.y;
        this.cacheMoveZ = movement.z;
        this.cacheOnGround = player.isOnGround();
        this.cacheMaxTicks = maxTicks;
        return prediction;
    }

    private Candidate selectCandidate(PlayerEntity player, ItemStack main, ItemStack off) {
        if (this.arrows.getValue() && player.isUsingItem()
                && player.getActiveItem().getItem() instanceof BowItem) {
            float pull = BowItem.getPullProgress(player.getItemUseTime());
            if (pull >= 0.1F) {
                return new Candidate(Kind.ARROW, pull * 3.0F, player.getPitch());
            }
        }
        // Main hand wins over the offhand, so an offhand crossbow never hides a held pearl.
        Candidate candidate = candidateFor(main, player);
        if (candidate != null) {
            return candidate;
        }
        return candidateFor(off, player);
    }

    private Candidate candidateFor(ItemStack stack, PlayerEntity player) {
        if (this.arrows.getValue() && chargedCrossbow(stack)) {
            return new Candidate(Kind.ARROW, 3.15F, player.getPitch());
        }
        if (!enabledThrowable(stack)) {
            return null;
        }
        if (stack.isOf(Items.ENDER_PEARL)) {
            return new Candidate(Kind.ENDER_PEARL, 1.5F, player.getPitch());
        }
        if (stack.isOf(Items.WIND_CHARGE)) {
            return new Candidate(Kind.WIND_CHARGE, 1.5F, player.getPitch());
        }
        // Splash potions are thrown 20 degrees above the look direction.
        return new Candidate(Kind.SPLASH_POTION, 0.5F, player.getPitch() - 20.0F);
    }

    private boolean enabledThrowable(ItemStack stack) {
        return stack.isOf(Items.ENDER_PEARL) && this.enderPearls.getValue()
                || stack.isOf(Items.WIND_CHARGE) && this.windCharges.getValue()
                || stack.isOf(Items.SPLASH_POTION) && this.splashPotions.getValue();
    }

    private static boolean chargedCrossbow(ItemStack stack) {
        if (!stack.isOf(Items.CROSSBOW) || !CrossbowItem.isCharged(stack)) {
            return false;
        }
        ChargedProjectilesComponent component = stack.get(DataComponentTypes.CHARGED_PROJECTILES);
        if (component == null) {
            return false;
        }
        for (ItemStack projectile : component.getProjectiles()) {
            if (projectile.isIn(ItemTags.ARROWS)) {
                return true;
            }
        }
        return false;
    }

    private EntityHitResult projectileEntityCollision(PlayerEntity player, Vec3d start, Vec3d end) {
        Box box = new Box(start, end).expand(0.3D);
        return ProjectileUtil.getEntityCollision(mc.world, player, start, end, box,
                entity -> entity != player && ENTITY_FILTER.test(entity), 0.0F);
    }

    /* --------------------------------------------------------------- render */

    private void drawPrediction(DrawContext context, Prediction prediction) {
        long now = Util.getMeasuringTimeMs();
        Kind kind = prediction.kind;
        int kindRgb = kind.rgb;

        List<float[]> screen = simplify(context, prediction);
        if (screen.size() >= 2) {
            int arcStart = ColorUtils.lerp(Theme.left(235), ColorUtils.rgba(kindRgb, 215), 0.12F);
            int arcEnd = ColorUtils.lerp(Theme.right(200), ColorUtils.rgba(kindRgb, 215), 0.35F);
            int segments = screen.size() - 1;
            // Soft halo pass first, then the crisp core pass so halos never wash the core line.
            for (int i = 1; i <= segments; i++) {
                float[] a = screen.get(i - 1);
                float[] b = screen.get(i);
                float t = i / (float) segments;
                int halo = ColorUtils.rgba(kindRgb, Math.round(36.0F * (1.0F - 0.55F * t)));
                drawCapsule(context, a[0], a[1], b[0], b[1], 6.0F, halo);
            }
            for (int i = 1; i <= segments; i++) {
                float[] a = screen.get(i - 1);
                float[] b = screen.get(i);
                float t = i / (float) segments;
                int core = ColorUtils.scaleAlpha(ColorUtils.lerp(arcStart, arcEnd, t), 1.0F - 0.28F * t);
                drawCapsule(context, a[0], a[1], b[0], b[1], 2.4F, core);
            }
            // Keep the last simulated point softly lit when the arc ends without a hit.
            if (prediction.landing == null) {
                float[] tip = screen.get(screen.size() - 1);
                RenderUtils.circle(context, tip[0], tip[1], 2.0F, ColorUtils.rgba(kindRgb, 190));
            }
        }

        if (this.landingMarker.getValue() && prediction.landing != null) {
            drawLandingMarker(context, prediction, now);
        }
    }

    /** Projects the simulated path and drops redundant sub-3px points for a light draw list. */
    private List<float[]> simplify(DrawContext context, Prediction prediction) {
        List<float[]> screen = new ArrayList<>();
        List<Vec3d> points = prediction.points;
        float[] previous = null;
        int lastIndex = points.size() - 1;
        for (int i = 0; i < points.size(); i++) {
            float[] projected = project(context, points.get(i));
            if (projected == null) {
                previous = null;
                continue;
            }
            boolean landingPoint = prediction.landing != null && i == lastIndex;
            if (previous == null || landingPoint
                    || Math.hypot(projected[0] - previous[0], projected[1] - previous[1]) >= 3.0D) {
                screen.add(projected);
                previous = projected;
            }
        }
        return screen;
    }

    /** Projects a world point to GUI pixels, or {@code null} when it is behind the camera. */
    private float[] project(DrawContext context, Vec3d worldPos) {
        if (mc.gameRenderer == null) {
            return null;
        }
        Vec3d ndc;
        try {
            ndc = mc.gameRenderer.project(worldPos);
        } catch (RuntimeException exception) {
            return null;
        }
        if (ndc == null || !Double.isFinite(ndc.x) || !Double.isFinite(ndc.y)
                || !Double.isFinite(ndc.z) || ndc.z < -1.0D || ndc.z > 1.0D) {
            return null;
        }
        float width = context.getScaledWindowWidth();
        float height = context.getScaledWindowHeight();
        float x = (float) ((ndc.x * 0.5D + 0.5D) * width);
        float y = (float) ((1.0D - (ndc.y * 0.5D + 0.5D)) * height);
        float margin = 600.0F;
        if (x < -margin || y < -margin || x > width + margin || y > height + margin) {
            return null;
        }
        return new float[]{x, y};
    }

    private void drawCapsule(DrawContext context, float x1, float y1, float x2, float y2,
                             float thickness, int color) {
        if (ColorUtils.alpha(color) <= 0) {
            return;
        }
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.05F) {
            return;
        }
        float angle = (float) Math.atan2(dy, dx);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x1, y1);
        matrices.rotate(angle);
        RenderUtils.roundedRect(context, 0.0F, -thickness / 2.0F, length, thickness,
                thickness / 2.0F, color);
        matrices.popMatrix();
    }

    private void drawLandingMarker(DrawContext context, Prediction prediction, long now) {
        float[] point = project(context, prediction.landing);
        if (point == null) {
            return;
        }
        float pulse = 0.5F + 0.5F * (float) Math.sin(now / 220.0D);
        int kindRgb = prediction.kind.rgb;
        float radius = 10.0F + 1.8F * pulse;
        RenderUtils.glow(context, point[0] - radius, point[1] - radius, radius * 2.0F,
                radius * 2.0F, radius, ColorUtils.rgba(kindRgb, 58), 3, 5.0F);
        RenderUtils.roundedBorder(context, point[0] - radius, point[1] - radius, radius * 2.0F,
                radius * 2.0F, radius, 1.8F,
                ColorUtils.rgba(kindRgb, Math.round(195.0F + 50.0F * pulse)));
        RenderUtils.circle(context, point[0], point[1], 2.6F, ColorUtils.rgba(kindRgb, 255));

        float[] stemTop = project(context, prediction.landing.add(0.0D, 1.1D, 0.0D));
        if (stemTop == null) {
            return;
        }
        drawCapsule(context, point[0], point[1] - radius, stemTop[0], stemTop[1], 1.4F,
                ColorUtils.rgba(kindRgb, 150));
        String text = prediction.kind.label + "  "
                + String.format(Locale.ROOT, "%.0fm", prediction.landing.distanceTo(prediction.start));
        float textWidth = RenderUtils.textWidth(mc.textRenderer, text);
        float chipWidth = textWidth + 12.0F;
        float chipHeight = 13.0F;
        float chipX = MathHelper.clamp(stemTop[0] - chipWidth / 2.0F, 4.0F,
                Math.max(4.0F, context.getScaledWindowWidth() - chipWidth - 4.0F));
        float chipY = MathHelper.clamp(stemTop[1] - chipHeight - 5.0F, 4.0F,
                Math.max(4.0F, context.getScaledWindowHeight() - chipHeight - 4.0F));
        RenderUtils.roundedRect(context, chipX, chipY, chipWidth, chipHeight, 4.5F,
                ColorUtils.rgba(0x0B0C10, 210));
        RenderUtils.roundedBorder(context, chipX, chipY, chipWidth, chipHeight, 4.5F, 1.0F,
                ColorUtils.rgba(kindRgb, 175));
        RenderUtils.text(context, mc.textRenderer, text, chipX + 6.0F, chipY + 2.5F,
                ColorUtils.rgba(0xF2FBFF, 242), true);
    }

    private enum Kind {
        ENDER_PEARL("Ender Pearl", 0x5EEAD4, 0.03D, 0.99D, 0.8D),
        WIND_CHARGE("Wind Charge", 0xBAE6FD, 0.0D, 1.0D, 1.0D),
        ARROW("Arrow", 0xFDE68A, 0.05D, 0.99D, 0.6D),
        SPLASH_POTION("Splash Potion", 0xF0ABFC, 0.05D, 0.99D, 0.8D);

        private final String label;
        private final int rgb;
        private final double gravity;
        private final double drag;
        private final double waterDrag;

        Kind(String label, int rgb, double gravity, double drag, double waterDrag) {
            this.label = label;
            this.rgb = rgb;
            this.gravity = gravity;
            this.drag = drag;
            this.waterDrag = waterDrag;
        }
    }

    private record Candidate(Kind kind, float speed, float pitch) {
    }

    private record Prediction(Kind kind, List<Vec3d> points, Vec3d landing, Vec3d start) {
    }
}
