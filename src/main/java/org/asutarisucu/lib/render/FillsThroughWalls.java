package org.asutarisucu.lib.render;

//#if MC < 12111
/** Only used from MC 1.21.11; older versions turn the depth test off with RenderSystem. */
public final class FillsThroughWalls {
    private FillsThroughWalls() {}
}
//#elseif MC < 260100
//$$ import com.mojang.blaze3d.pipeline.RenderPipeline;
//$$ import com.mojang.blaze3d.platform.DepthTestFunction;
//$$ import net.minecraft.client.gl.RenderPipelines;
//$$ import net.minecraft.client.render.LayeringTransform;
//$$ import net.minecraft.client.render.RenderLayer;
//$$ import net.minecraft.client.render.RenderSetup;
//$$ import net.minecraft.util.Identifier;
//$$
//$$ /**
//$$  * RenderLayers.debugFilledBox() with the depth test turned off, so the fill shows
//$$  * through blocks. Same pipeline snippet and render setup as vanilla's DEBUG_FILLED_BOX.
//$$  */
//$$ public final class FillsThroughWalls {
//$$     private static RenderLayer layer;
//$$
//$$     private FillsThroughWalls() {}
//$$
//$$     /** Built on first use. */
//$$     public static RenderLayer get() {
//$$         if (layer == null) {
//$$             RenderPipeline pipeline = RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
//$$                     .withLocation(Identifier.of("asutantweaks", "pipeline/fills_through_walls"))
//$$                     .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
//$$                     .withDepthWrite(false)
//$$                     .build();
//$$             layer = RenderLayer.of("asutantweaks_fills_through_walls",
//$$                     RenderSetup.builder(pipeline)
//$$                             .translucent()
//$$                             .layeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
//$$                             .build());
//$$         }
//$$         return layer;
//$$     }
//$$ }
//#else
//$$ import com.mojang.blaze3d.pipeline.DepthStencilState;
//$$ import com.mojang.blaze3d.pipeline.RenderPipeline;
//$$ import com.mojang.blaze3d.platform.CompareOp;
//$$ import net.minecraft.client.renderer.RenderPipelines;
//$$ import net.minecraft.client.renderer.rendertype.LayeringTransform;
//$$ import net.minecraft.client.renderer.rendertype.RenderSetup;
//$$ import net.minecraft.client.renderer.rendertype.RenderType;
//$$ import net.minecraft.resources.Identifier;
//$$ import org.asutarisucu.mixin.SearchItems.MixinRenderTypeInvoker;
//$$
//$$ /**
//$$  * RenderTypes.debugFilledBox() with the depth test turned off, so the fill shows
//$$  * through blocks. Same pipeline snippet and render setup as vanilla's DEBUG_FILLED_BOX.
//$$  */
//$$ public final class FillsThroughWalls {
//$$     private static RenderType type;
//$$
//$$     private FillsThroughWalls() {}
//$$
//$$     /** Built on first use. */
//$$     public static RenderType get() {
//$$         if (type == null) {
//$$             RenderPipeline pipeline = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
//$$                     .withLocation(Identifier.fromNamespaceAndPath("asutantweaks", "pipeline/fills_through_walls"))
//$$                     .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
//$$                     .build();
//$$             type = MixinRenderTypeInvoker.invokeCreate("asutantweaks_fills_through_walls",
//$$                     RenderSetup.builder(pipeline)
//$$                             .sortOnUpload()
//$$                             .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
//$$                             .createRenderSetup());
//$$         }
//$$         return type;
//$$     }
//$$ }
//#endif
