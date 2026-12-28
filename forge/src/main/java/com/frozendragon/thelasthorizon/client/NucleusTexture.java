package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

/**
 * Uploads the generated surface lazily on the render thread. The Minecraft
 * texture manager owns the image/GL texture, so it survives world changes
 * without creating a new texture every frame.
 */
final class NucleusTexture {
    private static final ResourceLocation ID =
            new ResourceLocation(Constants.MOD_ID, "procedural/comet_nucleus");

    private static final ResourceLocation PARENT=new ResourceLocation(Constants.MOD_ID,"procedural/pixel_comet_nucleus");
    private static final ResourceLocation PARENT_HEAT=new ResourceLocation(Constants.MOD_ID,"procedural/pixel_comet_heat");
    private NucleusTexture() {}

    static ResourceLocation get(){return get(ID,false,false);}
    static ResourceLocation parent(){return get(PARENT,true,false);}
    static ResourceLocation heat(){return get(PARENT_HEAT,true,true);}
    private static ResourceLocation get(ResourceLocation id,boolean pixelArt,boolean heat){
        TextureManager manager = Minecraft.getInstance().getTextureManager();
        if (!(manager.getTexture(id, null) instanceof DynamicTexture)) {
            int size = pixelArt?PixelCometNucleus.SIZE:ProceduralNucleus.SIZE;
            int[] pixels = pixelArt?(heat?PixelCometNucleus.heat():PixelCometNucleus.rock()):ProceduralNucleus.generate();
            NativeImage image = new NativeImage(size, size, false);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int argb = pixels[y * size + x];
                    // NativeImage's RGBA int is packed ABGR, not Java ARGB.
                    int abgr = (argb & 0xff00ff00)
                            | (argb >>> 16 & 0xff)
                            | ((argb & 0xff) << 16);
                    image.setPixelRGBA(x, y, abgr);
                }
            }
            DynamicTexture texture = new DynamicTexture(image);
            manager.register(id, texture);
            texture.bind();
            texture.setFilter(!pixelArt, false);
        }
        return id;
    }
}
