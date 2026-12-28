package com.frozendragon.thelasthorizon.entity;

import com.frozendragon.thelasthorizon.apocalypse.MeteorImpactProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** Short-lived physical projectile. All impacts run once, on the server. */
public final class MeteorEntity extends Entity {
    private static final EntityDataAccessor<Boolean> EXPLOSIVE =
            SynchedEntityData.defineId(MeteorEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SIZE =
            SynchedEntityData.defineId(MeteorEntity.class, EntityDataSerializers.FLOAT);
    private float blastPower = MeteorImpactProfile.MIN_POWER;
    private int age;
    private long created = -1;
    private boolean impacted;

    public MeteorEntity(EntityType<? extends MeteorEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData() {
        entityData.define(EXPLOSIVE, false);
        entityData.define(SIZE, 1.0F);
    }

    public void configure(boolean explosive, float size, float power) {
        entityData.set(EXPLOSIVE, explosive);
        entityData.set(SIZE, Float.isFinite(size) ? Math.max(.7F, Math.min(2.1F, size)) : 1.0F);
        blastPower = MeteorImpactProfile.clampPower(power);
    }
    public boolean explosive() { return entityData.get(EXPLOSIVE); }
    public float meteorSize() { return entityData.get(SIZE); }

    @Override public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 192.0 * 192.0;
    }

    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        float size = tag.contains("Size") ? tag.getFloat("Size") : 1F;
        // Old saved meteors keep roughly their former strength.
        float power = tag.contains("BlastPower") ? tag.getFloat("BlastPower") : 2.4F + size * 1.35F;
        configure(tag.getBoolean("Explosive"), size, power);
        age = tag.getInt("MeteorAge");
        created = tag.contains("Created") ? tag.getLong("Created") : -1;
        impacted = tag.getBoolean("Impacted");
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Explosive", explosive());
        tag.putFloat("Size", meteorSize());
        tag.putFloat("BlastPower", blastPower);
        tag.putInt("MeteorAge", age);
        tag.putLong("Created", created);
        tag.putBoolean("Impacted", impacted);
    }

    @Override public void tick() {
        super.tick();
        Vec3 from = position();
        Vec3 velocity = getDeltaMovement();
        Vec3 to = from.add(velocity);

        if (level().isClientSide) {
            // Predict the linear motion between server position updates.
            setPos(to.x, to.y, to.z);
            if (velocity.lengthSqr() > .001) trail(from, velocity);
            return;
        }

        ServerLevel server = (ServerLevel) level();
        if (created < 0) created = server.getGameTime();
        if (impacted || ++age > 140 || server.getGameTime() - created > 200 || !Level.OVERWORLD.equals(server.dimension())
                || to.y < server.getMinBuildHeight() - 4 || velocity.lengthSqr() < .01
                || !loaded(server, from, 2) || !loaded(server, to, 2)) {
            discard();
            return;
        }

        // Swept ray collision: fast meteors cannot tunnel through a roof.
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this,
                entity -> entity instanceof LivingEntity && entity.isAlive() && entity.isPickable() && !entity.isSpectator());
        // Also detect water/lava surfaces, which have no solid collision shape.
        BlockHitResult fluid = server.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, this));
        if (fluid.getType() != HitResult.Type.MISS
                && (hit.getType() == HitResult.Type.MISS || from.distanceToSqr(fluid.getLocation()) < from.distanceToSqr(hit.getLocation()))) {
            hit = fluid;
        }
        if (hit.getType() != HitResult.Type.MISS) {
            impact(server, hit);
            return;
        }
        setPos(to.x, to.y, to.z);
    }

    private void trail(Vec3 from, Vec3 velocity) {
        float size = meteorSize();
        for (int i = 0; i < 7; i++) {
            Vec3 p = from.add(velocity.scale(i / 7.0));
            double x = p.x + (random.nextDouble() - .5) * size;
            double y = p.y + size * .45 + (random.nextDouble() - .5) * size;
            double z = p.z + (random.nextDouble() - .5) * size;
            level().addAlwaysVisibleParticle(ParticleTypes.FLAME, x, y, z, 0, .025, 0);
            if ((i & 1) == 0) {
                level().addParticle(ParticleTypes.LARGE_SMOKE, x, y, z, 0, .04, 0);
            }
        }
    }

    private void impact(ServerLevel level, HitResult hit) {
        if (impacted) return;
        impacted = true;
        Vec3 point = hit.getLocation();
        // Avoid initiating explosion/block updates beside an unloaded chunk.
        if (!loaded(level, point, explosive() ? MeteorImpactProfile.padding(blastPower) : 5)) {
            discard();
            return;
        }
        setPos(point.x, point.y, point.z);
        boolean wet = hit instanceof BlockHitResult block
                && level.getFluidState(block.getBlockPos()).is(FluidTags.WATER);

        if (explosive()) {
            level.explode(this, null, MeteorExplosionCalculator.INSTANCE,
                    point.x, point.y + .12, point.z, blastPower, false, Level.ExplosionInteraction.TNT);
        } else {
            if (hit instanceof EntityHitResult entityHit && !wet) {
                Entity target = entityHit.getEntity();
                target.hurt(level.damageSources().onFire(), 6F);
                target.setSecondsOnFire(5);
            }
            if (!wet && level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) {
                ignite(level, hit, point);
            }
            level.playSound(null, point.x, point.y, point.z,
                    wet ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.FIRECHARGE_USE,
                    SoundSource.BLOCKS, 2.0F, wet ? .75F : .55F);
            level.sendParticles(wet ? ParticleTypes.CLOUD : ParticleTypes.FLAME,
                    point.x, point.y + .4, point.z, 30, .9, .5, .9, .045);
            level.sendParticles(ParticleTypes.SMOKE, point.x, point.y + .4, point.z,
                    16, .8, .5, .8, .035);
        }
        discard();
    }

    private void ignite(ServerLevel level, HitResult hit, Vec3 point) {
        if (hit instanceof BlockHitResult block) {
            tryFire(level, block.getBlockPos().relative(block.getDirection()));
        }
        BlockPos center = BlockPos.containing(point);
        int radius = meteorSize() > 1.15F ? 4 : 3;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius || random.nextFloat() > .40F) continue;
                int x = center.getX() + dx, z = center.getZ() + dz;
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                if (Math.abs(y - point.y) > 4) continue;
                tryFire(level, new BlockPos(x, y, z));
            }
        }
    }

    private static void tryFire(ServerLevel level, BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.isEmptyBlock(pos)) return;
        BlockState state = BaseFireBlock.getState(level, pos);
        if (state.canSurvive(level, pos)) level.setBlockAndUpdate(pos, state);
    }

    public static boolean loaded(ServerLevel level, Vec3 point, int padding) {
        BlockPos p = BlockPos.containing(point.x, level.getSeaLevel(), point.z);
        return level.hasChunksAt(p.offset(-padding, 0, -padding), p.offset(padding, 0, padding));
    }
}
