package com.example.hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public class CreakingModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("hunter", "creaking"), "main");
	private final ModelPart body;
	private final ModelPart head;
	private final ModelPart headwear;
	private final ModelPart right_arm;
	private final ModelPart left_arm;
	private final ModelPart right_leg;
	private final ModelPart left_leg;
	private final ModelPart wings;
	private final ModelPart left;
	private final ModelPart bone;
	private final ModelPart bone2;
	private final ModelPart left4;
	private final ModelPart bone7;
	private final ModelPart bone8;
	private final ModelPart left2;
	private final ModelPart bone3;
	private final ModelPart bone4;
	private final ModelPart left3;
	private final ModelPart bone5;
	private final ModelPart bone6;

	public CreakingModel(ModelPart root) {
		this.body = root.getChild("body");
		this.head = root.getChild("head");
		this.headwear = root.getChild("headwear");
		this.right_arm = root.getChild("right_arm");
		this.left_arm = root.getChild("left_arm");
		this.right_leg = root.getChild("right_leg");
		this.left_leg = root.getChild("left_leg");
		this.wings = root.getChild("wings");
		this.left = this.wings.getChild("left");
		this.bone = this.left.getChild("bone");
		this.bone2 = this.left.getChild("bone2");
		this.left4 = this.wings.getChild("left4");
		this.bone7 = this.left4.getChild("bone7");
		this.bone8 = this.left4.getChild("bone8");
		this.left2 = this.wings.getChild("left2");
		this.bone3 = this.left2.getChild("bone3");
		this.bone4 = this.left2.getChild("bone4");
		this.left3 = this.wings.getChild("left3");
		this.bone5 = this.left3.getChild("bone5");
		this.bone6 = this.left3.getChild("bone6");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition body = partdefinition.addOrReplaceChild("body", CubeListBuilder.create().texOffs(3, 34).addBox(-3.0F, 10.0F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(-1, 0).addBox(-2.0F, 5.0F, -1.0F, 4.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(2, 1).addBox(-0.5F, 6.0F, -0.25F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(-4, -2).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -15.0F, 0.0F));

		PartDefinition head = partdefinition.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -9.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -15.0F, 0.0F));

		PartDefinition headwear = partdefinition.addOrReplaceChild("headwear", CubeListBuilder.create().texOffs(0, 16).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(-0.5F)), PartPose.offset(0.0F, -15.0F, 0.0F));

		PartDefinition right_arm = partdefinition.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(30, -2).addBox(-1.0F, 0.0F, -2.0F, 2.0F, 9.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(30, -2).addBox(-1.0F, 10.0F, -2.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(34, 1).addBox(-0.5F, 9.0F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(-2, -2).addBox(-1.0F, -2.0F, -2.0F, 3.0F, 2.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(-3, -2).addBox(8.0F, -2.0F, -2.0F, 3.0F, 2.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(-5.0F, -13.0F, 0.0F));

		PartDefinition left_arm = partdefinition.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(30, -2).mirror().addBox(-1.0F, 10.0F, -2.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(30, -2).mirror().addBox(-1.0F, 0.0F, -2.0F, 2.0F, 9.0F, 4.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(34, 1).mirror().addBox(-0.5F, 9.0F, -0.75F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offset(5.0F, -13.0F, 0.0F));

		PartDefinition right_leg = partdefinition.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(32, 0).addBox(-1.0F, 3.0F, -1.0F, 2.0F, 10.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(32, 0).addBox(-1.0F, 14.0F, -1.0F, 2.0F, 16.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(33, 1).addBox(-0.5F, 13.0F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(-2.0F, -6.0F, 0.0F));

		PartDefinition left_leg = partdefinition.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(32, 0).mirror().addBox(-1.0F, 3.0F, -1.0F, 2.0F, 10.0F, 2.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(0, 0).addBox(-0.5F, 13.0F, -0.75F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(82, 1).mirror().addBox(-1.0F, 14.0F, -1.0F, 2.0F, 16.0F, 2.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offset(2.0F, -6.0F, 0.0F));

		PartDefinition wings = partdefinition.addOrReplaceChild("wings", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition left = wings.addOrReplaceChild("left", CubeListBuilder.create().texOffs(16, 0).addBox(-1.0F, -46.0F, 4.0F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(29.0F, -15.0F, -1.0F, 0.0F, 0.0F, -0.9599F));

		PartDefinition bone = left.addOrReplaceChild("bone", CubeListBuilder.create().texOffs(16, 0).addBox(35.5F, -73.0F, 3.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-26.5F, 15.75F, 1.0F, 0.0F, 0.0F, -0.1745F));

		PartDefinition bone2 = left.addOrReplaceChild("bone2", CubeListBuilder.create().texOffs(16, 0).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, -7.0F, 0.0F, 0.0F, 0.0F, -0.3491F));

		PartDefinition left4 = wings.addOrReplaceChild("left4", CubeListBuilder.create().texOffs(16, 0).addBox(-1.0F, -46.0F, 4.0F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(32.0F, -24.0F, 0.0F, 0.0F, 0.0F, -1.2217F));

		PartDefinition bone7 = left4.addOrReplaceChild("bone7", CubeListBuilder.create().texOffs(16, 0).addBox(35.5F, -73.0F, 3.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-26.5F, 15.75F, 1.0F, 0.0F, 0.0F, -0.1745F));

		PartDefinition bone8 = left4.addOrReplaceChild("bone8", CubeListBuilder.create().texOffs(16, 0).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, -7.0F, 0.0F, 0.0F, 0.0F, -0.3491F));

		PartDefinition left2 = wings.addOrReplaceChild("left2", CubeListBuilder.create().texOffs(16, 0).addBox(61.8181F, -95.2117F, 8.6741F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-37.0F, 62.5F, 19.0F, 3.0543F, 0.0F, -2.138F));

		PartDefinition bone3 = left2.addOrReplaceChild("bone3", CubeListBuilder.create().texOffs(16, 0).addBox(35.5F, -73.0F, 3.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(36.3181F, -33.4617F, 5.6741F, 0.0F, 0.0F, -0.1745F));

		PartDefinition bone4 = left2.addOrReplaceChild("bone4", CubeListBuilder.create().texOffs(16, 0).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(75.8181F, -56.2117F, 4.6741F, 0.0F, 0.0F, -0.3491F));

		PartDefinition left3 = wings.addOrReplaceChild("left3", CubeListBuilder.create().texOffs(16, 0).addBox(61.8181F, -95.2117F, 8.6741F, 2.0F, 9.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-64.0F, 45.5F, 21.0F, 3.0583F, 0.0262F, -1.8337F));

		PartDefinition bone5 = left3.addOrReplaceChild("bone5", CubeListBuilder.create().texOffs(16, 0).addBox(35.5F, -73.0F, 3.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(36.3181F, -33.4617F, 5.6741F, 0.0F, 0.0F, -0.1745F));

		PartDefinition bone6 = left3.addOrReplaceChild("bone6", CubeListBuilder.create().texOffs(16, 0).addBox(-5.0F, -50.0F, 4.0F, 2.0F, 18.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(75.8181F, -56.2117F, 4.6741F, 0.0F, 0.0F, -0.3491F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		float walk = limbSwing * 0.6662F;
		head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
		head.xRot = headPitch * Mth.DEG_TO_RAD;
		headwear.yRot = head.yRot;
		headwear.xRot = head.xRot;
		right_arm.xRot = Mth.cos(walk) * limbSwingAmount;
		left_arm.xRot = Mth.cos(walk + Mth.PI) * limbSwingAmount;
		right_leg.xRot = Mth.cos(walk + Mth.PI) * limbSwingAmount;
		left_leg.xRot = Mth.cos(walk) * limbSwingAmount;
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		body.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		head.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		headwear.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		right_arm.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		left_arm.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		right_leg.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		left_leg.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		wings.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
	}
}
