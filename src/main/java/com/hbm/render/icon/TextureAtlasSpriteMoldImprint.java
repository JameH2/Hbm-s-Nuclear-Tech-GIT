package com.hbm.render.icon;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

/**
 * Builds a mold icon at runtime by pressing the silhouette of another texture into the steel mold base.
 * Lets molds follow whatever shape a resource pack gives the original item.
 */
@SideOnly(Side.CLIENT)
public class TextureAtlasSpriteMoldImprint extends TextureAtlasSprite {

	private static final ResourceLocation BASE = new ResourceLocation(RefStrings.MODID, "textures/items/mold_steel_base.png");
	private final ResourceLocation shape;

	public TextureAtlasSpriteMoldImprint(String iconName, String shape) {
		super(iconName);
		this.shape = new ResourceLocation(shape);
	}

	@Override
	public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
		return true;
	}

	@Override
	public boolean load(IResourceManager man, ResourceLocation location) {
		try {
			BufferedImage base = read(man, BASE);
			BufferedImage mask;
			try {
				mask = read(man, shape);
			} catch(Exception ex) {
				// no shape texture (Tinkers missing), plain mold
				mask = null;
			}

			int w = base.getWidth();
			int h = base.getHeight();
			BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

			boolean[][] hole = new boolean[w][h];
			// keep the mold's one pixel rim intact
			if(mask != null) for(int x = 1; x < w - 1; x++) for(int y = 1; y < h - 1; y++) {
				int mx = x * mask.getWidth() / w;
				int my = y * mask.getHeight() / h;
				hole[x][y] = ((mask.getRGB(mx, my) >>> 24) & 0xFF) > 32;
			}

			for(int x = 0; x < w; x++) for(int y = 0; y < h; y++) {
				int pix = base.getRGB(x, y);
				if(hole[x][y]) {
					boolean shadow = !hole[x - 1][y] || !hole[x][y - 1];
					boolean light = !hole[x + 1][y] || !hole[x][y + 1];
					float mult = shadow ? 0.3F : light ? 0.85F : 0.5F;
					pix = scale(pix, mult);
				}
				out.setRGB(x, y, pix);
			}

			this.loadSprite(new BufferedImage[] {out}, null, false);
			return false;

		} catch(Exception ex) {
			// no base texture, let vanilla deal with the missing icon
			return true;
		}
	}

	private static BufferedImage read(IResourceManager man, ResourceLocation location) throws IOException {
		try(InputStream stream = man.getResource(location).getInputStream()) {
			return ImageIO.read(stream);
		}
	}

	private static int scale(int argb, float mult) {
		int a = argb & 0xFF000000;
		int r = Math.min(255, (int) (((argb >> 16) & 0xFF) * mult));
		int g = Math.min(255, (int) (((argb >> 8) & 0xFF) * mult));
		int b = Math.min(255, (int) ((argb & 0xFF) * mult));
		return a | (r << 16) | (g << 8) | b;
	}
}
