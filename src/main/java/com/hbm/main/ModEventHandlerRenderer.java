package com.hbm.main;

import java.awt.Color;

import java.util.List;
import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ICustomBlockHighlight;
import com.hbm.config.ClientConfig;
import com.hbm.config.RadiationConfig;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.entity.missile.EntityRideableRocket;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.pollution.PollutionHandler.PollutionType;
import com.hbm.items.IAnimatedItem;
import com.hbm.items.ModItems;
import com.hbm.items.armor.IArmorDisableModel;
import com.hbm.items.armor.IArmorDisableModel.EnumPlayerPart;
import com.hbm.items.armor.jetpack.JetpackPart;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.armor.ItemModOxy;
import com.hbm.items.weapon.sedna.factory.XFactoryDrill;
import com.hbm.packet.PermaSyncHandler;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.hbm.render.model.ModelMan;
import com.hbm.util.ArmorUtil;
import com.hbm.render.util.RenderScreenOverlay;
import com.hbm.util.Clock;
import com.hbm.world.biome.BiomeGenCraterBase;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.common.gameevent.TickEvent.WorldTickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityDropParticleFX;
import net.minecraft.client.particle.EntityRainFX;
import net.minecraft.client.particle.EntitySplashFX;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.IItemRenderer.ItemRenderType;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogColors;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.ForgeModContainer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GLContext;

public class ModEventHandlerRenderer {

	private float previousZoom = 4.0F;
	private boolean previousZoomActive = false;

	private static ModelMan manlyModel;
	private static boolean[] partsHidden = new boolean[7];
	private static final String[] FX_LAYER_FIELDS = new String[] { "fxLayers", "field_78876_b" };
	private static final String[] DROP_PARTICLE_MATERIAL_FIELDS = new String[] { "materialType", "field_70563_a" };

	@SubscribeEvent
	public void onRenderTickPre(TickEvent.RenderTickEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.thePlayer;

		if(event.phase == Phase.START) {
			// Zoom out third person view when inside a rocket
			if(player != null && player.ridingEntity != null && player.ridingEntity instanceof EntityRideableRocket) {
				if(previousZoomActive == false) {
					previousZoom = mc.entityRenderer.thirdPersonDistance;
					previousZoomActive = true;
				}
				mc.entityRenderer.thirdPersonDistance = 12.0F;
			} else {
				if(previousZoomActive == true) {
					previousZoomActive = false;
					mc.entityRenderer.thirdPersonDistance = previousZoom;
				}
			}

			tintWeatherParticles(mc);
		}
	}

	private void tintWeatherParticles(Minecraft mc) {
		if(mc == null || mc.theWorld == null || !(mc.theWorld.provider instanceof WorldProviderCelestial) || mc.effectRenderer == null) {
			return;
		}

		WorldProviderCelestial provider = (WorldProviderCelestial)mc.theWorld.provider;
		if(!provider.hasWeatherCycle() || mc.theWorld.getRainStrength(1.0F) <= 0.0F) {
			return;
		}

		Vec3 weatherColor = provider.getWeatherColor();

		List[] fxLayers = ReflectionHelper.getPrivateValue(EffectRenderer.class, mc.effectRenderer, FX_LAYER_FIELDS);
		if(fxLayers == null) {
			return;
		}

		for(List layer : fxLayers) {
			if(layer == null || layer.isEmpty()) {
				continue;
			}

			for(int i = 0; i < layer.size(); i++) {
				Object particle = layer.get(i);
				if(particle instanceof EntityRainFX) {
					EntityRainFX rainParticle = (EntityRainFX)particle;
					if(!(rainParticle instanceof EntitySplashFX)) {
						rainParticle.setParticleTextureIndex(Math.abs(rainParticle.getEntityId()) % 3);
					}
					rainParticle.setRBGColorF((float)weatherColor.xCoord, (float)weatherColor.yCoord, (float)weatherColor.zCoord);
				} else if(shouldTintWaterDropParticle(particle)) {
					((EntityDropParticleFX)particle).setRBGColorF((float)weatherColor.xCoord, (float)weatherColor.yCoord, (float)weatherColor.zCoord);
				}
			}
		}
	}

	private boolean shouldTintWaterDropParticle(Object particle) {
		if(!(particle instanceof EntityDropParticleFX)) {
			return false;
		}

		EntityDropParticleFX dropParticle = (EntityDropParticleFX)particle;
		Material material = ReflectionHelper.getPrivateValue(EntityDropParticleFX.class, dropParticle, DROP_PARTICLE_MATERIAL_FIELDS);
		return material == Material.water && !hasWaterSourceAbove(dropParticle);
	}

	private boolean hasWaterSourceAbove(EntityDropParticleFX dropParticle) {
		World world = dropParticle.worldObj;
		if(world == null) {
			return false;
		}

		int particleX = MathHelper.floor_double(dropParticle.posX);
		int particleY = MathHelper.floor_double(dropParticle.posY);
		int particleZ = MathHelper.floor_double(dropParticle.posZ);

		return World.doesBlockHaveSolidTopSurface(world, particleX, particleY + 1, particleZ)
			&& world.getBlock(particleX, particleY + 2, particleZ).getMaterial() == Material.water;
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public void onRenderPlayerPre(RenderPlayerEvent.Pre event) {

		EntityPlayer player = event.entityPlayer;
		RenderPlayer renderer = event.renderer;
		ItemStack held = player.getHeldItem();

		boolean isManly = PermaSyncHandler.boykissers.contains(player.getEntityId());

		for(int j = 0; j < 7; j++) {

			if(isManly) {
				partsHidden[j] = true;
				EnumPlayerPart type = EnumPlayerPart.values()[j];
				ModelRenderer box = getBoxFromType(renderer, type);
				box.isHidden = true;
			} else {
				partsHidden[j] = false;
			}
		}

		if(held != null) {
			IItemRenderer customRenderer = MinecraftForgeClient.getItemRenderer(held, IItemRenderer.ItemRenderType.EQUIPPED);
			if(customRenderer instanceof ItemRenderWeaponBase) {
				ItemRenderWeaponBase renderGun = (ItemRenderWeaponBase) customRenderer;
				if(renderGun.isAkimbo(player)) {
					partsHidden[EnumPlayerPart.LEFT_ARM.ordinal()] = true;
					ModelRenderer box = getBoxFromType(renderer, EnumPlayerPart.LEFT_ARM);
					box.isHidden = true;
				}
				if(renderGun.isLeftHanded()) {
					partsHidden[EnumPlayerPart.LEFT_ARM.ordinal()] = true;
					partsHidden[EnumPlayerPart.RIGHT_ARM.ordinal()] = true;
					getBoxFromType(renderer, EnumPlayerPart.LEFT_ARM).isHidden = true;
					getBoxFromType(renderer, EnumPlayerPart.RIGHT_ARM).isHidden = true;
				}
			}
		}

		if(isManly) {
			return;
		}

		for(int i = 1; i < 5; i++) {
			ItemStack stack = player.getEquipmentInSlot(i);

			if(stack != null && stack.getItem() instanceof IArmorDisableModel) {
				IArmorDisableModel disable = (IArmorDisableModel) stack.getItem();

				for(int j = 0; j < 7; j++) {
					EnumPlayerPart type = EnumPlayerPart.values()[j];
					ModelRenderer box = getBoxFromType(renderer, type);
					if(disable.disablesPart(player, stack, type) && !box.isHidden) {
						partsHidden[j] = true;
						box.isHidden = true;
					}
				}
			}
		}
	}

	@SubscribeEvent
	public void onRenderArmorEvent(RenderPlayerEvent.SetArmorModel event) {

		EntityPlayer player = event.entityPlayer;
		RenderPlayer renderer = event.renderer;

		boolean akimbo = false;
		boolean leftHand = false;

		ItemStack held = player.getHeldItem();

		if(held != null) {
			IItemRenderer customRenderer = MinecraftForgeClient.getItemRenderer(held, IItemRenderer.ItemRenderType.EQUIPPED);
			if(customRenderer instanceof ItemRenderWeaponBase) {
				ItemRenderWeaponBase renderGun = (ItemRenderWeaponBase) customRenderer;
				if(renderGun.isAkimbo(player)) akimbo = true;
				if(renderGun.isLeftHanded()) leftHand = true;
			}
		}

		boolean isManly = PermaSyncHandler.boykissers.contains(player.getEntityId());

		if(akimbo) {
			ModelBiped biped = renderer.modelBipedMain;
			renderer.modelArmorChestplate.bipedLeftArm.rotateAngleY = renderer.modelArmor.bipedLeftArm.rotateAngleY = biped.bipedLeftArm.rotateAngleY =
					0.1F + biped.bipedHead.rotateAngleY;
			if(!isManly) {
				AbstractClientPlayer acp = (AbstractClientPlayer) player;
				Minecraft.getMinecraft().getTextureManager().bindTexture(acp.getLocationSkin());
				biped.bipedLeftArm.isHidden = false;
				biped.bipedLeftArm.render(0.0625F);
			}
		}

		if(leftHand) {
			ModelBiped biped = renderer.modelBipedMain;
			renderer.modelArmorChestplate.bipedLeftArm.rotateAngleY = renderer.modelArmor.bipedLeftArm.rotateAngleY = biped.bipedLeftArm.rotateAngleY =
					0.1F + biped.bipedHead.rotateAngleY;
			renderer.modelArmorChestplate.bipedRightArm.rotateAngleY = renderer.modelArmor.bipedRightArm.rotateAngleY = biped.bipedRightArm.rotateAngleY =
					-0.5F + biped.bipedHead.rotateAngleY;

			if(!isManly) {
				AbstractClientPlayer acp = (AbstractClientPlayer) player;
				Minecraft.getMinecraft().getTextureManager().bindTexture(acp.getLocationSkin());
				biped.bipedLeftArm.isHidden = false;
				biped.bipedLeftArm.render(0.0625F);
				biped.bipedRightArm.isHidden = false;
				biped.bipedRightArm.render(0.0625F);
			}
		}

		if(isManly) {
			if(manlyModel == null)
				manlyModel = new ModelMan();
			float interp = event.partialRenderTick;
			float yawHead = player.prevRotationYawHead + (player.rotationYawHead - player.prevRotationYawHead) * interp;
			float yawOffset = player.prevRenderYawOffset + (player.renderYawOffset - player.prevRenderYawOffset) * interp;
			float yaw = yawHead - yawOffset;
			float yawWrapped = MathHelper.wrapAngleTo180_float(yawHead - yawOffset);
			float pitch = player.rotationPitch;
			float f6 = player.prevLimbSwingAmount + (player.limbSwingAmount - player.prevLimbSwingAmount) * interp;
			float f7 = player.limbSwing - player.limbSwingAmount * (1.0F - interp);
			if(f6 > 1.0F) {
				f6 = 1.0F;
			}

			manlyModel.render(event.entityPlayer, f7, f6, yawWrapped, yaw, pitch, 0.0625F, renderer);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
	public void onRenderPlayerPost(RenderPlayerEvent.Post event) {

		RenderPlayer renderer = event.renderer;

		for(int j = 0; j < 7; j++) {
			EnumPlayerPart type = EnumPlayerPart.values()[j];
			if(partsHidden[j]) {
				getBoxFromType(renderer, type).isHidden = false;
			}
		}
	}

	private boolean wasRiding;

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderRidingPlayerPre(RenderPlayerEvent.Pre event) {
		wasRiding = event.entityPlayer.ridingEntity instanceof EntityRideableRocket;
		if(!wasRiding) return;

		GL11.glPushMatrix();

		GL11.glRotated(-event.entityPlayer.ridingEntity.rotationPitch, 0, 0, 1);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onRenderRidingPlayerPost(RenderPlayerEvent.Post event) {
		if(!wasRiding) return;

		GL11.glPopMatrix();
	}

	@SubscribeEvent
	public void onRenderHeldGun(RenderPlayerEvent.Pre event) {

		EntityPlayer player = event.entityPlayer;
		RenderPlayer renderer = event.renderer;
		ItemStack held = player.getHeldItem();

		if(held == null) return;

		if(held.getItem() instanceof IAnimatedItem) {
			if(((IAnimatedItem<?>) held.getItem()).shouldPlayerModelAim(held)) {
				renderer.modelBipedMain.aimedBow = true;
				renderer.modelArmor.aimedBow = true;
				renderer.modelArmorChestplate.aimedBow = true;
			}
		}

		if(held.getItem() instanceof ItemGunBaseNT) {
			renderer.modelBipedMain.aimedBow = true;
			renderer.modelArmor.aimedBow = true;
			renderer.modelArmorChestplate.aimedBow = true;

			//technically not necessary but it probably fixes some issues with mods that implement their armor weirdly
			IItemRenderer customRenderer = MinecraftForgeClient.getItemRenderer(held, IItemRenderer.ItemRenderType.EQUIPPED);
			if(customRenderer instanceof ItemRenderWeaponBase) {
				ItemRenderWeaponBase renderGun = (ItemRenderWeaponBase) customRenderer;
				if(renderGun.isAkimbo(player)) {
					ModelBiped biped = renderer.modelBipedMain;
					renderer.modelArmorChestplate.bipedLeftArm.rotateAngleY = renderer.modelArmor.bipedLeftArm.rotateAngleY = biped.bipedLeftArm.rotateAngleY = 0.1F + biped.bipedHead.rotateAngleY;
				}
				if(renderGun.isLeftHanded()) {
					ModelBiped biped = renderer.modelBipedMain;
					renderer.modelArmorChestplate.bipedLeftArm.rotateAngleY = renderer.modelArmor.bipedLeftArm.rotateAngleY = biped.bipedLeftArm.rotateAngleY = 0.1F + biped.bipedHead.rotateAngleY;
					renderer.modelArmorChestplate.bipedRightArm.rotateAngleY = renderer.modelArmor.bipedRightArm.rotateAngleY = biped.bipedRightArm.rotateAngleY = -0.5F + biped.bipedHead.rotateAngleY;
				}
			}
		}
	}

	@SubscribeEvent
	public void onRenderAkimbo(RenderPlayerEvent.Specials.Pre event) {

		EntityPlayer player = event.entityPlayer;
		RenderPlayer renderer = event.renderer;
		ItemStack held = player.getHeldItem();
		if(held == null) return;

		IItemRenderer customRenderer = MinecraftForgeClient.getItemRenderer(held, IItemRenderer.ItemRenderType.EQUIPPED);

		if(customRenderer instanceof ItemRenderWeaponBase) {
			ItemRenderWeaponBase renderWeapon = (ItemRenderWeaponBase) customRenderer;
			if(renderWeapon.isAkimbo(player) || renderWeapon.isLeftHanded()) {
				GL11.glPushMatrix();
				renderer.modelBipedMain.bipedLeftArm.isHidden = false;
				renderer.modelBipedMain.bipedLeftArm.postRender(0.0625F);
				//vanilla bullshit
				GL11.glTranslatef(-0.0625F, 0.4375F, 0.0625F);
				float scale = 0.375F;
				GL11.glTranslatef(0.25F, 0.1875F, -0.1875F);
				GL11.glScalef(scale, scale, scale);
				GL11.glRotatef(60.0F, 0.0F, 0.0F, 1.0F);
				GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
				GL11.glRotatef(20.0F, 0.0F, 0.0F, 1.0F);
				// forge bullshit
				GL11.glEnable(GL12.GL_RESCALE_NORMAL);
				GL11.glTranslatef(0.0F, -0.3F, 0.0F);
				GL11.glScalef(1.5F, 1.5F, 1.5F);
				GL11.glRotatef(50.0F, 0.0F, 1.0F, 0.0F);
				GL11.glRotatef(335.0F, 0.0F, 0.0F, 1.0F);
				GL11.glTranslatef(-0.9375F, -0.0625F, 0.0F);
				if(renderWeapon.isLeftHanded()) {
					GL11.glTranslatef(0.1875F, 0F, 0.0F);
					renderWeapon.setupThirdPerson(held);
					renderWeapon.renderEquippedAkimbo(held, player);
				} else {
					renderWeapon.setupThirdPersonAkimbo(held);
					renderWeapon.renderEquippedAkimbo(held, player);
				}
				GL11.glDisable(GL12.GL_RESCALE_NORMAL);
				GL11.glPopMatrix();
			}
		}
	}

	@SubscribeEvent
	public void onRenderHeldItem(RenderPlayerEvent.Specials.Pre event) {

		EntityPlayer player = event.entityPlayer;
		//RenderPlayer renderer = event.renderer;

		boolean isManly = PermaSyncHandler.boykissers.contains(player.getEntityId());
		if(!isManly) return;

		if(manlyModel == null)
			manlyModel = new ModelMan();

		event.renderItem = false;

		float f2 = 1.3333334F;

		ItemStack held = player.getHeldItem();

		if(held == null)
			return;

		GL11.glPushMatrix();
		manlyModel.rightArm.postRender(0.0625F);
		GL11.glTranslatef(-0.0625F, 0.4375F, 0.0625F);

		if(player.fishEntity != null) {
			held = new ItemStack(Items.stick);
		}

		EnumAction enumaction = null;

		if(player.getItemInUseCount() > 0) {
			enumaction = held.getItemUseAction();
		}

		IItemRenderer customRenderer = MinecraftForgeClient.getItemRenderer(held, IItemRenderer.ItemRenderType.EQUIPPED);
		boolean is3D = (customRenderer != null && customRenderer.shouldUseRenderHelper(IItemRenderer.ItemRenderType.EQUIPPED, held, IItemRenderer.ItemRendererHelper.BLOCK_3D));

		if(is3D || held.getItem() instanceof ItemBlock && RenderBlocks.renderItemIn3d(Block.getBlockFromItem(held.getItem()).getRenderType())) {
			f2 = 0.5F;
			GL11.glTranslatef(0.0F, 0.1875F, -0.3125F);
			f2 *= 0.75F;
			GL11.glRotatef(20.0F, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
			GL11.glScalef(-f2, -f2, f2);
		} else if(held.getItem() == Items.bow) {
			f2 = 0.625F;
			GL11.glTranslatef(0.0F, 0.125F, 0.3125F);
			GL11.glRotatef(-20.0F, 0.0F, 1.0F, 0.0F);
			GL11.glScalef(f2, -f2, f2);
			GL11.glRotatef(-100.0F, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
		} else if(held.getItem().isFull3D()) {
			f2 = 0.625F;

			if(held.getItem().shouldRotateAroundWhenRendering()) {
				GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
				GL11.glTranslatef(0.0F, -0.125F, 0.0F);
			}

			if(player.getItemInUseCount() > 0 && enumaction == EnumAction.block) {
				GL11.glTranslatef(0.05F, 0.0F, -0.1F);
				GL11.glRotatef(-50.0F, 0.0F, 1.0F, 0.0F);
				GL11.glRotatef(-10.0F, 1.0F, 0.0F, 0.0F);
				GL11.glRotatef(-60.0F, 0.0F, 0.0F, 1.0F);
			}

			GL11.glTranslatef(0.0F, 0.1875F, 0.0F);
			GL11.glScalef(f2, -f2, f2);
			GL11.glRotatef(-100.0F, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
		} else {
			f2 = 0.375F;
			GL11.glTranslatef(0.25F, 0.1875F, -0.1875F);
			GL11.glScalef(f2, f2, f2);
			GL11.glRotatef(60.0F, 0.0F, 0.0F, 1.0F);
			GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(20.0F, 0.0F, 0.0F, 1.0F);
		}

		float f3;
		int k;
		float f12;

		if(held.getItem().requiresMultipleRenderPasses()) {
			for(k = 0; k < held.getItem().getRenderPasses(held.getItemDamage()); ++k) {
				int i = held.getItem().getColorFromItemStack(held, k);
				f12 = (float) (i >> 16 & 255) / 255.0F;
				f3 = (float) (i >> 8 & 255) / 255.0F;
				float f4 = (float) (i & 255) / 255.0F;
				GL11.glColor4f(f12, f3, f4, 1.0F);
				RenderManager.instance.itemRenderer.renderItem(player, held, k);
			}
		} else {
			k = held.getItem().getColorFromItemStack(held, 0);
			float f11 = (float) (k >> 16 & 255) / 255.0F;
			f12 = (float) (k >> 8 & 255) / 255.0F;
			f3 = (float) (k & 255) / 255.0F;
			GL11.glColor4f(f11, f12, f3, 1.0F);
			RenderManager.instance.itemRenderer.renderItem(player, held, 0);
		}

		GL11.glPopMatrix();
	}

	private static ModelRenderer getBoxFromType(RenderPlayer renderer, EnumPlayerPart part) {

		switch(part) {
		case BODY: return renderer.modelBipedMain.bipedBody;
		case HAT: return renderer.modelBipedMain.bipedHeadwear;
		case HEAD: return renderer.modelBipedMain.bipedHead;
		case LEFT_ARM: return renderer.modelBipedMain.bipedLeftArm;
		case LEFT_LEG: return renderer.modelBipedMain.bipedLeftLeg;
		case RIGHT_ARM: return renderer.modelBipedMain.bipedRightArm;
		case RIGHT_LEG: return renderer.modelBipedMain.bipedRightLeg;
		default: return null;
		}
	}

	@SubscribeEvent
	public void onDrawHighlight(DrawBlockHighlightEvent event) {

		EntityPlayer player = MainRegistry.proxy.me();

		if(player.getHeldItem() != null && player.getHeldItem().getItem() instanceof ItemBlock) {
			Block b = Block.getBlockFromItem(player.getHeldItem().getItem());
			if(b instanceof BlockDummyable) {
				((BlockDummyable) b).drawPlacementHighlight(player, event.partialTicks);
				event.setCanceled(true);
				return;
			}
		}

		if(player.getHeldItem() != null && player.getHeldItem().getItem() == ModItems.gun_drill) {
			XFactoryDrill.drawBlockHighlight(player, player.getHeldItem(), event.partialTicks);
			event.setCanceled(true);
			return;
		}

		MovingObjectPosition mop = event.target;

		if(mop != null && mop.typeOfHit == MovingObjectType.BLOCK) {
			Block b = event.player.worldObj.getBlock(mop.blockX, mop.blockY, mop.blockZ);
			if(b instanceof ICustomBlockHighlight) {
				ICustomBlockHighlight cus = (ICustomBlockHighlight) b;

				if(cus.shouldDrawHighlight(event.player.worldObj, mop.blockX, mop.blockY, mop.blockZ)) {
					cus.drawHighlight(event, event.player.worldObj, mop.blockX, mop.blockY, mop.blockZ);
					event.setCanceled(true);
				}
			}
		}
	}

	float renderSoot = 0;

	@SubscribeEvent
	public void worldTick(WorldTickEvent event) {

		if(event.phase == WorldTickEvent.Phase.START && RadiationConfig.enableSootFog) {

			float step = 0.05F;
			float soot = PermaSyncHandler.pollution[PollutionType.SOOT.ordinal()];

			if(Math.abs(renderSoot - soot) < step) {
				renderSoot = soot;
			} else if(renderSoot < soot) {
				renderSoot += step;
			} else if(renderSoot > soot) {
				renderSoot -= step;
			}
		}
	}

	public static float lastFogDensity;

	@SubscribeEvent(priority = EventPriority.LOW)
	public void thickenFog(FogDensity event) {
		if(event.entity.worldObj.provider instanceof WorldProviderCelestial) {
			WorldProviderCelestial provider = (WorldProviderCelestial) event.entity.worldObj.provider;
			lastFogDensity = provider.fogDensity(event);

			if(lastFogDensity > 0) {
				if(GLContext.getCapabilities().GL_NV_fog_distance) {
					GL11.glFogi(34138, 34139);
				}
				GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_EXP);

				event.density = lastFogDensity;
				event.setCanceled(true);

				return;
			}
		}

		float soot = (float) (renderSoot - RadiationConfig.sootFogThreshold);

		if(soot > 0 && RadiationConfig.enableSootFog) {

			float farPlaneDistance = (float) (Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16);
			float fogDist = farPlaneDistance / (1 + soot * 5F / (float) RadiationConfig.sootFogDivisor);
			GL11.glFogf(GL11.GL_FOG_START, 0);
			GL11.glFogf(GL11.GL_FOG_END, fogDist);

			if(GLContext.getCapabilities().GL_NV_fog_distance) {
				GL11.glFogi(34138, 34139);
			}

			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.LOW)
	public void tintFog(FogColors event) {

		EntityPlayer player = MainRegistry.proxy.me();
		if(player.worldObj.getBlock((int) Math.floor(player.posX), (int) Math.floor(player.posY), (int) Math.floor(player.posZ)).getMaterial() != Material.water) {
			Vec3 color = getFogBlendColor(player.worldObj, (int) Math.floor(player.posX), (int) Math.floor(player.posZ), event.red, event.green, event.blue, event.renderPartialTicks);
			if(color != null) {
				event.red = (float) color.xCoord;
				event.green = (float) color.yCoord;
				event.blue = (float) color.zCoord;
			}
		}

		float soot = (float) (renderSoot - RadiationConfig.sootFogThreshold);
		float sootColor = 0.15F;
		float sootReq = (float) RadiationConfig.sootFogDivisor;
		if(soot > 0 && RadiationConfig.enableSootFog) {
			float interp = Math.min(soot / sootReq, 1F);
			event.red = event.red * (1 - interp) + sootColor * interp;
			event.green = event.green * (1 - interp) + sootColor * interp;
			event.blue = event.blue * (1 - interp) + sootColor * interp;
		}

		long rainbowRemaining = ModEventHandlerClient.rainbowTimestamp + ModEventHandlerClient.rainbowDuration - System.currentTimeMillis();
		if(rainbowRemaining > 0) {
			long elapsed = System.currentTimeMillis() - ModEventHandlerClient.rainbowTimestamp;
			float alpha = 0.7F;
			if(elapsed < 500) {
				alpha *= (elapsed / 500.0F);
			} else if(rainbowRemaining < 1000) {
				alpha *= (rainbowRemaining / 1000.0F);
			}

			float hue = (float) ((System.currentTimeMillis() % 3750) / 3750.0);
			Color rainbowFog = Color.getHSBColor(hue, 0.85F, 1.0F);
			float r = rainbowFog.getRed() / 255.0F;
			float g = rainbowFog.getGreen() / 255.0F;
			float b = rainbowFog.getBlue() / 255.0F;

			event.red = event.red * (1.0F - alpha) + r * alpha;
			event.green = event.green * (1.0F - alpha) + g * alpha;
			event.blue = event.blue * (1.0F - alpha) + b * alpha;
		}
	}

	@SubscribeEvent
	public void onRenderHand(RenderHandEvent event) {

		//can't use player.getHeldItem() here because the item rendering persists for a few frames after hitting the switch key
		ItemStack toRender = Minecraft.getMinecraft().entityRenderer.itemRenderer.itemToRender;

		if(toRender != null) {
			IItemRenderer renderer = MinecraftForgeClient.getItemRenderer(toRender, ItemRenderType.EQUIPPED_FIRST_PERSON);

			if(renderer instanceof ItemRenderWeaponBase) {
				((ItemRenderWeaponBase) renderer).setPerspectiveAndRender(toRender, event.partialTicks);
				event.setCanceled(true);
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderHUD(RenderGameOverlayEvent.Pre event) {
		Tessellator tess = Tessellator.instance;
		
		//TODO: using ALL doesn't work as anticipated - still hides in F1. need a different event for this
		if(event.type == ElementType.ALL) {
			if(ClientConfig.BADGES_HUD.get()) RenderScreenOverlay.renderBadges(event.resolution, Minecraft.getMinecraft().ingameGUI);
		}

		if(event.type == ElementType.HOTBAR && (ModEventHandlerClient.shakeTimestamp + ModEventHandlerClient.shakeDuration - System.currentTimeMillis()) > 0 && ClientConfig.NUKE_HUD_SHAKE.get()) {
			double mult = (ModEventHandlerClient.shakeTimestamp + ModEventHandlerClient.shakeDuration - System.currentTimeMillis()) / (double) ModEventHandlerClient.shakeDuration * 2;
			double horizontal = MathHelper.clamp_double(Math.sin(System.currentTimeMillis() * 0.02), -0.7, 0.7) * 15;
			double vertical = MathHelper.clamp_double(Math.sin(System.currentTimeMillis() * 0.01 + 2), -0.7, 0.7) * 3;
			GL11.glTranslated(horizontal * mult, vertical * mult, 0);
		} else if(event.type == ElementType.AIR) {
			EntityPlayer player = Minecraft.getMinecraft().thePlayer;
			int width = event.resolution.getScaledWidth();
			int height = event.resolution.getScaledHeight();

			// If we're suffocating for a reason other than water, render the HUD bubbles
			int air = HbmLivingProps.getOxy(player);
			if(air < 100) {
				GuiIngame gui = Minecraft.getMinecraft().ingameGUI;

				GL11.glEnable(GL11.GL_BLEND);
				int left = width / 2 + 91;
				int top = height - GuiIngameForge.right_height;

				int full = MathHelper.ceiling_double_int((double)(air - 2) * 10.0D / 100.0D);
				int partial = MathHelper.ceiling_double_int((double)air * 10.0D / 100.0D) - full;

				for(int i = 0; i < full + partial; ++i) {
					gui.drawTexturedModalRect(left - i * 8 - 9, top, (i < full ? 16 : 25), 18, 9, 9);
				}
				GuiIngameForge.right_height += 10;

				GL11.glDisable(GL11.GL_BLEND);

				// Prevent regular bubbles rendering
				event.setCanceled(true);
			}

			ItemStack tankStack = ArmorUtil.getOxygenTank(player);
			if(tankStack != null) {
				ItemModOxy tank = (ItemModOxy)tankStack.getItem();

				float tot = (float)ItemModOxy.getFuel(tankStack) / (float)tank.getMaxFuel();

				GL11.glDisable(GL11.GL_TEXTURE_2D);
				int right = width / 2 + 91;
				int top = height - GuiIngameForge.right_height + 3;
				tess.startDrawingQuads();
				tess.setColorOpaque_F(0.25F, 0.25F, 0.25F);
				tess.addVertex(right - 81.5, top - 0.5, 0);
				tess.addVertex(right - 81.5, top + 4.5, 0);
				tess.addVertex(right + 0.5, top + 4.5, 0);
				tess.addVertex(right + 0.5, top - 0.5, 0);
				tess.setColorOpaque_F(1F - tot, tot, tot);
				tess.addVertex(right - 81 * tot, top, 0);
				tess.addVertex(right - 81 * tot, top + 4, 0);
				tess.addVertex(right, top + 4, 0);
				tess.addVertex(right, top, 0);
				tess.draw();
				GL11.glEnable(GL11.GL_TEXTURE_2D);

				GuiIngameForge.right_height += 6;
				event.setCanceled(true);
			}
		}

	}

	private static boolean fogInit = false;
	private static int fogX;
	private static int fogZ;
	private static Vec3 fogRGBMultiplier;
	private static boolean doesBiomeApply = false;
	private static long fogTimer = 0;

	/** Same procedure as getting the blended sky color but for fog */
	public static Vec3 getFogBlendColor(World world, int playerX, int playerZ, float red, float green, float blue, double partialTicks) {

		long millis = Clock.get_ms() - fogTimer;
		if(playerX == fogX && playerZ == fogZ && fogInit && millis < 3000) return fogRGBMultiplier;

		fogInit = true;
		fogTimer = Clock.get_ms();
		GameSettings settings = Minecraft.getMinecraft().gameSettings;
		int[] ranges = ForgeModContainer.blendRanges;
		int distance = 0;

		if(settings.fancyGraphics && settings.renderDistanceChunks >= 0) {
			distance = ranges[Math.min(settings.renderDistanceChunks, ranges.length - 1)];
		}

		float r = 0F;
		float g = 0F;
		float b = 0F;

		int divider = 0;
		doesBiomeApply = false;

		for(int x = -distance; x <= distance; x++) {
			for(int z = -distance; z <= distance; z++) {
				BiomeGenBase biome = world.getBiomeGenForCoords(playerX + x,  playerZ + z);
				Vec3 color = getBiomeFogColors(world, biome, red, green, blue, partialTicks);
				r += color.xCoord;
				g += color.yCoord;
				b += color.zCoord;
				divider++;
			}
		}

		fogX = playerX;
		fogZ = playerZ;

		if(doesBiomeApply) {
			fogRGBMultiplier = Vec3.createVectorHelper(r / divider, g / divider, b / divider);
		} else {
			fogRGBMultiplier = null;
		}

		return fogRGBMultiplier;
	}

	/** Returns the current biome's fog color adjusted for brightness if in a crater, or the world's cached fog color if not */
	public static Vec3 getBiomeFogColors(World world, BiomeGenBase biome, float r, float g, float b, double partialTicks) {

		if(biome instanceof BiomeGenCraterBase) {
			int color = biome.getSkyColorByTemp(biome.temperature);
			r = ((color & 0xff0000) >> 16) / 255F;
			g = ((color & 0x00ff00) >> 8) / 255F;
			b = (color & 0x0000ff) / 255F;

			float celestialAngle = world.getCelestialAngle((float) partialTicks);
			float skyBrightness = MathHelper.clamp_float(MathHelper.cos(celestialAngle * (float) Math.PI * 2.0F) * 2.0F + 0.5F, 0F, 1F);
			r *= skyBrightness;
			g *= skyBrightness;
			b *= skyBrightness;

			doesBiomeApply = true;
		}

		return Vec3.createVectorHelper(r, g, b);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void setJetpackRotationsPre(RenderPlayerEvent.Pre event) {
		GL11.glPushMatrix();
		
		ItemStack jetpack = JetpackPart.getWornJetpack(event.entityPlayer);
		if(jetpack == null) return;
		HbmPlayerProps props = HbmPlayerProps.getData(event.entityPlayer);
		if(!props.wasFlying || props.lastJetpackMode == null) return;
		
		props.lastJetpackMode.flightModel.handleRotationRendering(event.entityPlayer);
		event.entityPlayer.limbSwingAmount = 0F;
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void setJetpackRotationsPost(RenderPlayerEvent.Post event) {
		GL11.glPopMatrix();
	}
}
