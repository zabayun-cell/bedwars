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
        if (target == null) {
            // Dipanggil lewat /summon atau spawn egg: tetap ada, hanya menatap pemain terdekat
            var near = level.getNearestPlayer(this, 48);
            if (near != null) {
                face(near.getEyePosition());
            }
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(target);
        if (player == null || player.level() != level || player.isSpectator() || tickCount > kind.lifetime) {
            vanish(level);
            return;
        }
        double distance = distanceTo(player);
        boolean looked = isLookedAt(player);
        if (looked && !seen) {
            dev.unexpected.data.Journal.record(player, "monster:" + kind.id());
        }
        seen |= looked;
        lookTicks = looked ? lookTicks + 1 : 0;
        if (!charging) {
            face(player.getEyePosition());
        }
        if (copy || kind.behavior == Kind.Behavior.MIRROR) {
            mirror(player);
            return;
        }
        switch (kind.behavior) {
            case FLEE_FAR -> vanishIf(level, distance < 18);
            case FLEE_NEAR -> vanishIf(level, distance < 14);
            case SHY -> vanishIf(level, distance < 8);
            case LOOK_AWAY -> vanishIf(level, distance < 10 || (seen && !looked));
            case STILL -> vanishIf(level, distance < 4);
            case SIT -> vanishIf(level, distance > 24);
            case FADE -> vanishIf(level, distance < 6 && random.nextInt(60) == 0);
            case APPROACH -> {
                if (!looked && tickCount % 40 == 0) {
                    step(player.position().subtract(position()).normalize().scale(2));
                }
                vanishIf(level, distance < 5);
            }
            case FOLLOW -> {
                if (distance > 16 && tickCount % 10 == 0) {
                    getNavigation().moveTo(player, 0.9);
                } else if (distance <= 14) {
                    getNavigation().stop();
                }
                vanishIf(level, lookTicks > 40);
            }
            case WANDER -> {
                if (tickCount % 80 == 0) {
                    getNavigation().moveTo(getX() + random.nextInt(17) - 8, getY(), getZ() + random.nextInt(17) - 8, 0.6);
                }
                vanishIf(level, distance < 6);
            }
            case TELEPORT -> {
                if (!looked && seen && tickCount % 60 == 0) {
                    double angle = random.nextDouble() * Math.PI * 2;
                    step(player.position().add(Math.cos(angle) * 18, 0, Math.sin(angle) * 18).subtract(position()));
                    seen = false;
                }
                vanishIf(level, distance < 7);
            }
            case CHARGE -> {
                charging |= lookTicks > 5 && tickCount > 40;
                if (charging) {
                    setPos(position().add(player.position().subtract(position()).normalize().scale(1.4)));
                    face(player.getEyePosition());
                    if (distanceTo(player) < 2.5) {
                        Payloads.jumpscare(player);
                        Effects.sound(player, "jumpscare", player.position(), 1f, 1f);
                        discard();
                    }
                }
            }
            default -> {
            }
        }
    }

    private void face(Vec3 at) {
        lookAt(EntityAnchorArgument.Anchor.EYES, at);
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }

    private void step(Vec3 delta) {
        if (level().noCollision(this, getBoundingBox().move(delta))) {
            setPos(position().add(delta));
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
            if (dev.unexpected.Unexpected.config().particles) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 12, 0.2, 0.6, 0.2, 0.01);
            }
            discard();
        }
    }
}
