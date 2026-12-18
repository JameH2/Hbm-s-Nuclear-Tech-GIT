package com.hbm.blocks.network;

import api.hbm.conveyor.IConveyorBelt;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.entity.item.EntityBoatRubber;
import com.hbm.entity.item.EntityMovingConveyorObject;
import com.hbm.entity.item.EntityMovingItem;
import com.hbm.entity.item.EntityTNTPrimedBase;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.List;

public abstract class BlockConveyorBase extends Block implements IConveyorBelt, ITooltipProvider {

	@SideOnly(Side.CLIENT)
	protected IIcon sideIcon;

	public BlockConveyorBase() {
		super(Material.iron);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister iconRegister) {
		super.registerBlockIcons(iconRegister);
		this.sideIcon = iconRegister.registerIcon(RefStrings.MODID + ":conveyor_side");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int metadata) {

		if((metadata == 2 || metadata == 3) && (side == 4 || side == 5))
			return this.sideIcon;
		if((metadata == 4 || metadata == 5) && (side == 2 || side == 3))
			return this.sideIcon;

		return super.getIcon(side, metadata);
	}

	@Override
	public boolean canItemStay(World world, int x, int y, int z, Vec3 itemPos) {
		return true;
	}

	@Override
	public Vec3 getTravelLocation(World world, int x, int y, int z, Vec3 itemPos, double speed) {

		ForgeDirection dir = this.getTravelDirection(world, x, y, z, itemPos);
		//snapping point
		Vec3 snap = this.getClosestSnappingPosition(world, x, y, z, itemPos);
		//snapping point + speed
		Vec3 dest = Vec3.createVectorHelper(snap.xCoord - dir.offsetX * speed, snap.yCoord - dir.offsetY * speed, snap.zCoord - dir.offsetZ * speed);
		//delta to get to that point
		Vec3 motion = Vec3.createVectorHelper((dest.xCoord - itemPos.xCoord), (dest.yCoord - itemPos.yCoord), (dest.zCoord - itemPos.zCoord));
		double len = motion.lengthVector();
		if(len == 0) return snap;
		//the effective destination towards "dest" after taking speed into consideration
		Vec3 ret = Vec3.createVectorHelper(itemPos.xCoord + motion.xCoord / len * speed, itemPos.yCoord + motion.yCoord / len * speed, itemPos.zCoord + motion.zCoord / len * speed);
		return ret;
	}

	public ForgeDirection getInputDirection(World world, int x, int y, int z) {
		return ForgeDirection.getOrientation(world.getBlockMetadata(x, y, z));
	}

	public ForgeDirection getOutputDirection(World world, int x, int y, int z) {
		return ForgeDirection.getOrientation(world.getBlockMetadata(x, y, z)).getOpposite();
	}

	public ForgeDirection getTravelDirection(World world, int x, int y, int z, Vec3 itemPos) {
		return ForgeDirection.getOrientation(world.getBlockMetadata(x, y, z));
	}

	@Override
	public Vec3 getClosestSnappingPosition(World world, int x, int y, int z, Vec3 itemPos) {

		ForgeDirection dir = this.getTravelDirection(world, x, y, z, itemPos);

		itemPos.xCoord = MathHelper.clamp_double(itemPos.xCoord, x, x + 1);
		itemPos.zCoord = MathHelper.clamp_double(itemPos.zCoord, z, z + 1);

		double posX = x + 0.5;
		double posZ = z + 0.5;

		if(dir.offsetX != 0) {
			posX = itemPos.xCoord;
		}
		if(dir.offsetZ != 0) {
			posZ = itemPos.zCoord;
		}

		return Vec3.createVectorHelper(posX, y + 0.25, posZ);
	}

	@Override
	public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {

		if(!world.isRemote) {

			if(entity instanceof EntityItem && entity.ticksExisted > 10 && !entity.isDead) {

				EntityMovingItem item = new EntityMovingItem(world);
				item.setItemStack(((EntityItem) entity).getEntityItem().copy());
				Vec3 pos = Vec3.createVectorHelper(entity.posX, entity.posY, entity.posZ);
				Vec3 snap = this.getClosestSnappingPosition(world, x, y, z, pos);
				item.setPositionAndRotation(snap.xCoord, snap.yCoord, snap.zCoord, 0, 0);
				world.spawnEntityInWorld(item);

				entity.setDead();
				return;
			}
		}

		moveEntityOnBelt(world, x, y, z, entity);
	}

	public static final double ENTITY_BELT_SPEED = 0.0625D;
	private static final double GROUND_FRICTION = 0.6D * 0.91D;
	protected void moveEntityOnBelt(World world, int x, int y, int z, Entity entity) {
		if(!canBeltMoveEntity(world, entity)) return;
		if(MathHelper.floor_double(entity.posX) != x || MathHelper.floor_double(entity.posZ) != z) return;

		AxisAlignedBB belt = this.getCollisionBoundingBoxFromPool(world, x, y, z);
		if(belt == null || Math.abs(entity.boundingBox.minY - belt.maxY) > 0.0625D) return;

		Vec3 target = this.getTravelLocation(world, x, y, z, Vec3.createVectorHelper(entity.posX, y + 0.25D, entity.posZ), ENTITY_BELT_SPEED);
		double dX = target.xCoord - entity.posX;
		double dZ = target.zCoord - entity.posZ;
		if(Double.isNaN(dX) || Double.isNaN(dZ)) return;

		double friction = getEntityFriction(entity);
        // TNT go VROOM like playa
		if(entity instanceof EntityTNTPrimed || entity instanceof EntityTNTPrimedBase) {
			float slipperiness = world.getBlock(x, MathHelper.floor_double(entity.boundingBox.minY) - 1, z).slipperiness;
			if(slipperiness > 0.6F) {
				double accel = (1D - GROUND_FRICTION) / GROUND_FRICTION;
				double scale = Math.min(slipperiness * 0.91D, 0.98D) / friction;
				entity.motionX = (entity.motionX + dX * accel) * scale;
				entity.motionZ = (entity.motionZ + dZ * accel) * scale;
				return;
			}
		}

		double accel = (1D - friction) / friction;
		entity.motionX += dX * accel;
		entity.motionZ += dZ * accel;
	}

	protected static double getEntityFriction(Entity entity) {
		if(entity instanceof EntityLivingBase) {
			if(entity.isInWater()) return 0.8D;
			if(entity.handleLavaMovement()) return 0.5D;
			return GROUND_FRICTION;
		}
		if(entity instanceof EntityTNTPrimed || entity instanceof EntityTNTPrimedBase) return 0.98D * 0.7D;
		if(entity instanceof EntityXPOrb) return 0.6D * 0.98D;
		if(entity instanceof EntityBoat || entity instanceof EntityBoatRubber) return 0.5D * 0.99D;
		if(entity instanceof EntityMinecart) return 0.5D;
		return GROUND_FRICTION;
	}

	public static boolean canBeltMoveEntity(World world, Entity entity) {
		if(entity.isDead || entity.noClip
        || entity.width <= 0 || entity.height <= 0
        || entity.ridingEntity != null
        || !entity.onGround) return false;

		if(entity instanceof EntityItem || entity instanceof EntityMovingConveyorObject
        || entity instanceof IProjectile || entity instanceof EntityFishHook || entity instanceof EntityFireball
        || entity instanceof EntityHanging) return false;

		if(entity instanceof EntityPlayer) {
			EntityPlayer player = (EntityPlayer) entity;
			if(player.capabilities.isFlying || player.isSneaking()) return false;
			return world.isRemote && player == MainRegistry.proxy.me();
		}

		if(entity instanceof EntityLivingBase) return !world.isRemote;
		return true;
	}

	public static int renderID = RenderingRegistry.getNextAvailableRenderId();

	@Override
	public int getRenderType() {
		return renderID;
	}

	@Override
	public boolean isOpaqueCube() {
		return false;
	}

	@Override
	public boolean renderAsNormalBlock() {
		return false;
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.25F, 1.0F);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.25, z + 1);
	}

	@Override
	public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase player, ItemStack itemStack) {
		int i = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;

		if(i == 0) {
			world.setBlockMetadataWithNotify(x, y, z, 2, 2);
		}
		if(i == 1) {
			world.setBlockMetadataWithNotify(x, y, z, 5, 2);
		}
		if(i == 2) {
			world.setBlockMetadataWithNotify(x, y, z, 3, 2);
		}
		if(i == 3) {
			world.setBlockMetadataWithNotify(x, y, z, 4, 2);
		}
	}

	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		this.addStandardInfo(stack, player, list, ext);
	}
}