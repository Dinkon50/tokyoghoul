package com.animerpg;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Рисует учителя по скину игрока из textures/entity/teacher/<id>.png */
public class TeacherRenderer extends HumanoidMobRenderer<Teacher, PlayerModel<Teacher>> {
    private final PlayerModel<Teacher> classic;
    private final PlayerModel<Teacher> slim;

    public TeacherRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        classic = model;
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(Teacher entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        model = Teachers.byId(entity.teacherId()).slim() ? slim : classic;
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Teacher entity) {
        return new ResourceLocation(AnimeRpg.ID, "textures/entity/teacher/" + entity.teacherId() + ".png");
    }

    @Mod.EventBusSubscriber(modid = AnimeRpg.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.TEACHER.get(), TeacherRenderer::new);
        }
    }
}
