package dev.unexpected.entity;

import dev.unexpected.net.Payloads;
import dev.unexpected.world.Effects;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Satu kelas untuk semua entitas. Tidak pernah memberi damage dan tidak disimpan ke dunia. */
public class Apparition extends PathfinderMob {
    public final Kind kind;
    private UUID target;
    private boolean copy;
    private boolean seen;
    private boolean charging;
    private int lookTicks;
    private Vec3 lastTargetPos;

    public Apparition(EntityType<? extends Apparition> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
        this.setSilent(true);
    }

    public void haunt(ServerPlayer player, boolean copy) {
        this.target = player.getUUID();
        this.copy = copy;
    }

    public boolean belongsTo(ServerPlayer player) {
        return player.getUUID().equals(target);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return target == null || belongsTo(player);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        ServerPlayer player = target == null ? null : level.getServer().getPlayerList().getPlayer(target);
        if (player == null || player.level() != level || player.isSpectator() || tickCount > kind.lifetime) {
            vanish(level);
            return;
        }
        double distance = distanceTo(player);
        boolean looked = isLookedAt(player);
        seen |= looked;
        lookTicks = looked ? lookTicks + 1 : 0;
        if (!charging) {
            lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        if (copy) {
            mirror(player);
            return;
        }
        switch (kind) {
            case TALL_MAN -> vanishIf(level, distance < 18);
            case SMILE -> vanishIf(level, seen && !looked);
            case PEEKER -> vanishIf(level, distance < 8);
            case KRAMPUS -> vanishIf(level, distance < 14);
            case BEDROOM -> vanishIf(level, distance < 2);
            case GUEST -> vanishIf(level, distance > 24);
            case LONER -> vanishIf(level, distance < 6 && random.nextInt(60) == 0);
            case STRANGER -> {
                if (!looked && tickCount % 40 == 0) {
                    Vec3 step = player.position().subtract(position()).normalize().scale(2);
                    if (level.noCollision(this, getBoundingBox().move(step))) {
                        setPos(position().add(step));
                    }
                }
                vanishIf(level, distance < 6);
            }
            case FOLLOWER -> {
                if (distance > 16 && tickCount % 10 == 0) {
                    getNavigation().moveTo(player, 0.9);
                } else if (distance <= 14) {
                    getNavigation().stop();
                }
                vanishIf(level, lookTicks > 40);
            }
            case WATCHER -> {
                charging |= lookTicks > 5 && tickCount > 40;
                if (charging) {
                    Vec3 step = player.position().subtract(position()).normalize().scale(1.4);
                    setPos(position().add(step));
                    lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                    if (distanceTo(player) < 2.5) {
                        Payloads.jumpscare(player);
                        Effects.sound(player, "jumpscare", player.position(), 1f, 1f);
                        discard();
                    }
                }
            }
        }
    }

    /** The Copy: meniru gerak pemain dari kejauhan. */
    private void mirror(ServerPlayer player) {
        if (lastTargetPos != null) {
            Vec3 delta = player.position().subtract(lastTargetPos);
            if (delta.lengthSqr() < 4 && level().noCollision(this, getBoundingBox().move(delta))) {
                setPos(position().add(delta));
            }
        }
        lastTargetPos = player.position();
        setShiftKeyDown(player.isShiftKeyDown());
        if (distanceTo(player) < 8 && level() instanceof ServerLevel level) {
            vanish(level);
        }
    }

    private boolean isLookedAt(ServerPlayer player) {
        Vec3 to = getEyePosition().subtract(player.getEyePosition()).normalize();
        return player.getViewVector(1f).dot(to) > 0.96 && player.hasLineOfSight(this);
    }

    private void vanishIf(ServerLevel level, boolean condition) {
        if (condition) {
            vanish(level);
        }
    }

    private void vanish(ServerLevel level) {
        if (!isRemoved()) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 12, 0.2, 0.6, 0.2, 0.01);
            discard();
        }
    }
}
