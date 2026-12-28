package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.Constants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

/** Cached cropped plate textures and their separate molten fault emissive masks. */
final class EndRiftTexture {
    record Plate(int id,int x,int y,int width,int height,double cx,double cy,ResourceLocation crust,ResourceLocation magma) {}
    private static Plate[] plates;
    private EndRiftTexture() {}

    static Plate[] ensure() {
        TextureManager manager=Minecraft.getInstance().getTextureManager();
        if(plates!=null){
            boolean loaded=true;
            for(Plate p:plates)if(!(manager.getTexture(p.crust,null) instanceof DynamicTexture)
                    || !(manager.getTexture(p.magma,null) instanceof DynamicTexture)){loaded=false;break;}
            if(loaded)return plates;
        }
        var parts=ProceduralEndRift.generateParts();
        Plate[] result=new Plate[parts.length];
        for(int i=0;i<parts.length;i++){
            var p=parts[i];
            ResourceLocation crust=new ResourceLocation(Constants.MOD_ID,"procedural/end_plate_"+p.id());
            ResourceLocation magma=new ResourceLocation(Constants.MOD_ID,"procedural/end_magma_"+p.id());
            if(!(manager.getTexture(crust,null) instanceof DynamicTexture))upload(manager,crust,p.width(),p.height(),p.crust());
            if(!(manager.getTexture(magma,null) instanceof DynamicTexture))upload(manager,magma,p.width(),p.height(),p.magma());
            result[i]=new Plate(p.id(),p.x(),p.y(),p.width(),p.height(),p.cx(),p.cy(),crust,magma);
        }
        plates=result;
        return plates;
    }

    private static void upload(TextureManager manager,ResourceLocation id,int w,int h,int[] pixels){
        NativeImage image=new NativeImage(w,h,false);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int argb=pixels[y*w+x];
            int abgr=(argb&0xff00ff00)|(argb>>>16&0xff)|((argb&0xff)<<16);
            image.setPixelRGBA(x,y,abgr);
        }
        DynamicTexture texture=new DynamicTexture(image);
        manager.register(id,texture);
        texture.bind();
        texture.setFilter(true,false);
    }
}
