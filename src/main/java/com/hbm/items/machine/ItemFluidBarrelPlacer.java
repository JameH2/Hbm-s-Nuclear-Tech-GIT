package com.hbm.items.machine;

import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class ItemFluidBarrelPlacer extends ItemFluidIDMulti {

	@Override
	@SideOnly(Side.CLIENT)
	public void registerIcons(IIconRegister reg) {
		this.itemIcon = reg.registerIcon(this.getIconString());
		this.overlayIcon = reg.registerIcon(this.getIconString() + "_overlay");
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		// no primary/secondary swap, only the fluid picker
		if(world.isRemote && player.isSneaking()) {
			player.openGui(MainRegistry.instance, 0, world, 0, 0, 0);
		}
		return stack;
	}

	@Override
	public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float fX, float fY, float fZ) {
		// consume the click so the client doesn't fall through to onItemRightClick (which would open the GUI when sneaking)
		return true;
	}

    @Override
	public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float fX, float fY, float fZ) {
        if(world.isRemote) return false;

		FluidType type = getType(stack, true);
		if(type == Fluids.NONE) return true;

		Block clicked = world.getBlock(x, y, z);
		if(!clicked.isReplaceable(world, x, y, z)) {
			ForgeDirection dir = ForgeDirection.getOrientation(side);
			x += dir.offsetX;
			y += dir.offsetY;
			z += dir.offsetZ;
		}

		if(!player.canPlayerEdit(x, y, z, side, stack)) return true;
		if(!world.getBlock(x, y, z).isReplaceable(world, x, y, z)) return true;

		Block barrel = ModBlocks.barrel_dev;
		if(!world.setBlock(x, y, z, barrel)) return true;

		TileEntity te = world.getTileEntity(x, y, z);
		if(te instanceof TileEntityBarrel) {
			TileEntityBarrel tile = (TileEntityBarrel) te;
			boolean sink = player.isSneaking();
			tile.tank.setTankType(type);
			tile.tank.setFill(sink ? 0 : tile.tank.getMaxFill());
			tile.mode = (short)(sink ? 0 : 2);
			tile.setInventorySlotContents(sink ? 4 : 2, new ItemStack(ModItems.fluid_barrel_infinite));
			tile.markDirty();
		}

		world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, barrel.stepSound.func_150496_b(), (barrel.stepSound.getVolume() + 1.0F) / 2.0F, barrel.stepSound.getPitch() * 0.8F);
		return true;
	}
    
	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		list.add(I18nUtil.resolveKey(getUnlocalizedName() + ".info"));
		list.add("   " + getType(stack, true).getLocalizedName());
		list.add(I18nUtil.resolveKey(getUnlocalizedName() + ".info2"));
		list.add(I18nUtil.resolveKey(getUnlocalizedName() + ".info3"));
		list.add(I18nUtil.resolveKey(getUnlocalizedName() + ".info4"));
	}
}
