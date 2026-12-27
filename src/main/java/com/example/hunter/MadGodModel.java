package com.example.hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;

import java.util.EnumSet;
public class MadGodModel extends EntityModel<LivingEntityRenderState> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(Identifier.fromNamespaceAndPath("hunter", "madgod"), "main");
	public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("hunter", "textures/entity/madgod.png");
	private final ModelPart head;
	private final ModelPart right_arm;
	private final ModelPart left_arm;
	private final ModelPart right_leg;
	private final ModelPart left_leg;

	public MadGodModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.right_arm = root.getChild("right_arm");
		this.left_arm = root.getChild("left_arm");
		this.right_leg = root.getChild("right_leg");
		this.left_leg = root.getChild("left_leg");
	}

	// Blockbench 5.2.4 export. Keep the upper body UVs inside opaque areas of the atlas.
	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		// The export's negative box UVs put the front artwork at (0, 2) and
		// (1, 2), but send other faces off the atlas. Map the fronts separately.
		var front = EnumSet.of(Direction.NORTH);
		var otherFaces = EnumSet.complementOf(front);
		partdefinition.addOrReplaceChild("body", CubeListBuilder.create()
			.texOffs(3, 34).addBox(-3.0F, 10.0F, -1.0F, 6.0F, 2.0F, 2.0F)
			.texOffs(33, 43).addBox(-2.0F, 5.0F, -1.75F, 4.0F, 1.0F, 3.0F, otherFaces)
			.texOffs(0, 0).addBox(-1.5F, 6.0F, -1.25F, 3.0F, 4.0F, 2.0F)
			.texOffs(44, 16).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 5.0F, 4.0F, otherFaces)
			.texOffs(0, 2).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 5.0F, 0.0F, front)
			.texOffs(1, 2).addBox(-2.0F, 5.0F, -1.75F, 4.0F, 1.0F, 0.0F, front),
			PartPose.offset(0.0F, -15.0F, 0.0F));

		partdefinition.addOrReplaceChild("head", CubeListBuilder.create().texOffs(6, 6).addBox(-4.0F, -9.0F, MadGodStare.FACE_Z, 8.0F, 8.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, MadGodStare.HEAD_PIVOT_Y, 0.0F));

		partdefinition.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(32, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(32, 0).addBox(-1.0F, 10.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(34, 1).addBox(-0.5F, 9.0F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(34, 32).addBox(-1.0F, -2.0F, -1.5F, 3.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(-5.0F, -13.0F, 0.0F));

		partdefinition.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(34, 32).mirror().addBox(-2.0F, -2.0F, -1.5F, 3.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(32, 0).mirror().addBox(-1.0F, 10.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(32, 0).mirror().addBox(-1.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(34, 1).mirror().addBox(-0.5F, 9.0F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offset(5.0F, -13.0F, 0.0F));

		partdefinition.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(32, 0).addBox(-1.0F, 3.0F, -1.0F, 2.0F, 10.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(32, 0).addBox(-1.0F, 14.0F, -1.0F, 2.0F, 16.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(33, 1).addBox(-0.5F, 13.0F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(-2.0F, -6.0F, 0.0F));

		partdefinition.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(32, 0).mirror().addBox(-1.0F, 3.0F, -1.0F, 2.0F, 10.0F, 2.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(0, 0).addBox(-0.5F, 13.0F, -0.75F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(32, 0).mirror().addBox(-1.0F, 14.0F, -1.0F, 2.0F, 16.0F, 2.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offset(2.0F, -6.0F, 0.0F));

		PartDefinition wings = partdefinition.addOrReplaceChild("wings", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition left = wings.addOrReplaceChild("left", CubeListBuilder.create().texOffs(124, 110).addBox(-1.0F, -46.0F, 4.0F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(29.0F, -15.0F, -1.0F, 0.0F, 0.0F, -0.9599F));

		PartDefinition bone = left.addOrReplaceChild("bone", CubeListBuilder.create(), PartPose.offsetAndRotation(-26.5F, 15.75F, 1.0F, 0.0F, 0.0F, -0.1745F));

		bone.addOrReplaceChild("cube_r1", CubeListBuilder.create().texOffs(124, 110).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 6.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(36.5F, -57.25F, 4.0F, 1.7453F, 0.0F, 0.0F));

		PartDefinition bone9 = bone.addOrReplaceChild("bone9", CubeListBuilder.create(), PartPose.offset(36.5F, -58.0F, 4.0F));

		bone9.addOrReplaceChild("cube_r2", CubeListBuilder.create().texOffs(124, 110).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 3.0F, -7.0F, -3.098F, 0.0F, 0.0F));

		left.addOrReplaceChild("bone2", CubeListBuilder.create().texOffs(124, 110).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, -7.0F, 0.0F, 0.0F, 0.0F, -0.3491F));

		PartDefinition left4 = wings.addOrReplaceChild("left4", CubeListBuilder.create().texOffs(124, 110).addBox(-1.0F, -46.0F, 4.0F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(32.0F, -24.0F, 0.0F, 0.0F, 0.0F, -1.2217F));

		left4.addOrReplaceChild("bone7", CubeListBuilder.create().texOffs(124, 110).addBox(35.5F, -73.0F, 3.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-26.5F, 15.75F, 1.0F, 0.0F, 0.0F, -0.1745F));

		left4.addOrReplaceChild("bone8", CubeListBuilder.create().texOffs(124, 110).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, -7.0F, 0.0F, 0.0F, 0.0F, -0.3491F));

		PartDefinition left2 = wings.addOrReplaceChild("left2", CubeListBuilder.create().texOffs(124, 110).addBox(61.8181F, -95.2117F, 8.6741F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-37.0F, 62.5F, 19.0F, 3.0543F, 0.0F, -2.138F));

		PartDefinition bone3 = left2.addOrReplaceChild("bone3", CubeListBuilder.create(), PartPose.offsetAndRotation(36.3181F, -33.4617F, 5.6741F, 0.0F, 0.0F, -0.1745F));

		bone3.addOrReplaceChild("cube_r3", CubeListBuilder.create().texOffs(124, 110).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(36.5F, -55.0F, 3.0F, -1.7017F, 0.0F, 0.0F));

		PartDefinition bone17 = bone3.addOrReplaceChild("bone17", CubeListBuilder.create(), PartPose.offsetAndRotation(36.5F, -55.0F, 8.0F, -1.789F, 0.0F, 0.0F));

		bone17.addOrReplaceChild("cube_r4", CubeListBuilder.create().texOffs(124, 122).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 0.25F, -0.5F, -1.7017F, 0.0F, 0.0F));

		left2.addOrReplaceChild("bone4", CubeListBuilder.create().texOffs(124, 110).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(75.8181F, -56.2117F, 4.6741F, 0.0F, 0.0F, -0.3491F));

		PartDefinition left3 = wings.addOrReplaceChild("left3", CubeListBuilder.create().texOffs(124, 110).addBox(61.8181F, -95.2117F, 8.6741F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F))
		.texOffs(124, 110).addBox(61.8181F, -95.2117F, 8.6741F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-64.0F, 45.5F, 21.0F, 3.0583F, 0.0262F, -1.8337F));

		left3.addOrReplaceChild("bone5", CubeListBuilder.create().texOffs(124, 110).addBox(35.5F, -73.0F, 3.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(36.3181F, -33.4617F, 5.6741F, 0.0F, 0.0F, -0.1745F));

		left3.addOrReplaceChild("bone6", CubeListBuilder.create().texOffs(124, 110).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(75.8181F, -56.2117F, 4.6741F, 0.0F, 0.0F, -0.3491F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		float walk = state.walkAnimationPos * 0.6662F;
		float limbSwingAmount = state.walkAnimationSpeed;
		head.yRot = state.yRot * Mth.DEG_TO_RAD;
		head.xRot = state.xRot * Mth.DEG_TO_RAD;
		right_arm.xRot = Mth.cos(walk) * limbSwingAmount;
		left_arm.xRot = Mth.cos(walk + Mth.PI) * limbSwingAmount;
		right_leg.xRot = Mth.cos(walk + Mth.PI) * limbSwingAmount;
		left_leg.xRot = Mth.cos(walk) * limbSwingAmount;
	}

	static void renderAura(float ticks, PoseStack poses, SubmitNodeCollector collector) {
		// All sprouts use the same material and pose; submit the whole orbit together.
		float scale = 0.55F;
		poses.pushPose();
		poses.scale(scale, -scale, scale);
		collector.submitCustomGeometry(poses, RenderTypes.debugFilledBox(), (pose, vertices) -> {
			var boxes = ChunkCorruptionRenderer.boxes(pose, vertices, 0xFFFFFFFF);
			for (int i = 0; i < 12; i++) {
				double angle = ticks * 0.022 + i * 2.4;
				float x = (float) (0.95 * Math.cos(angle) / scale);
				float y = (float) ((1.25 - i * 0.24 + 0.07 * Math.sin(angle * 2)) / -scale);
				float z = (float) (0.88 * Math.sin(angle) / scale);
				float age = (ticks + i * 13) % RimCorruption.LIFETIME;
				RimCorruption.sprout((dx, dy, dz, w, h, d) ->
					boxes.draw(x + dx, y + dy, z + dz, w, h, d), age, 0.52F, 0.3F);
			}
		});
		poses.popPose();
	}

	void renderFirstPersonArm(HumanoidArm side, PoseStack poses, SubmitNodeCollector collector, int light) {
		ModelPart arm = side == HumanoidArm.RIGHT ? right_arm : left_arm;
		poses.pushPose();
		// Fit the longer arm between the vanilla shoulder and hand anchors.
		poses.translate(arm.getInitialPose().x() / 16.0F, 2.0F / 16.0F, 0.0F);
		poses.scale(1.0F, 12.0F / 19.0F, 1.0F);
		arm.loadPose(PartPose.ZERO);
		collector.submitModelPart(arm, poses, RenderTypes.entityCutout(TEXTURE), light, OverlayTexture.NO_OVERLAY, null);
		poses.popPose();
	}
}
