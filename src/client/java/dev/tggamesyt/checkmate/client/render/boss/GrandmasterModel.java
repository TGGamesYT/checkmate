package dev.tggamesyt.checkmate.client.render.boss;

import dev.tggamesyt.checkmate.Checkmate;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The Grandmaster's Blockbench model (made for 1.17), on today's model API, with its idle animation. */
@SuppressWarnings("unused")
public class GrandmasterModel extends EntityModel<GrandmasterRenderState> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(Checkmate.id("the_grandmaster"), "main");
	/** Eye centres (middle of each lens of the glasses) in model pixels, relative to the root, without the idle bob. */
	public static final float EYE_X = 7.5F, EYE_Y = -39.5F, EYE_Z = -12.0F;
	private final KeyframeAnimation idle;

	public GrandmasterModel(ModelPart root) {
		super(root);
		this.idle = GrandmasterAnimation.IDLE.bake(root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition The_grandmaster = partdefinition.addOrReplaceChild("The_grandmaster", CubeListBuilder.create(), PartPose.offset(-7.5F, -30.5F, 4.0F));

		PartDefinition Head = The_grandmaster.addOrReplaceChild("Head", CubeListBuilder.create().texOffs(0, 33).addBox(-11.0F, -12.0F, 1.0F, 20.0F, 23.0F, 18.0F, new CubeDeformation(0.0F))
		.texOffs(124, 19).addBox(-9.0F, 11.0F, 1.0F, 16.0F, 4.0F, 0.0F, new CubeDeformation(0.0F))
		.texOffs(79, 33).addBox(-8.5F, 7.25F, 0.0F, 15.0F, 4.0F, 19.0F, new CubeDeformation(0.0F))
		.texOffs(0, 0).addBox(-12.0F, -21.0F, -1.0F, 22.0F, 9.0F, 24.0F, new CubeDeformation(0.0F))
		.texOffs(82, 56).addBox(-12.0F, -12.0F, 13.0F, 22.0F, 24.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(82, 90).addBox(-10.0F, -23.0F, 18.0F, 18.0F, 23.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(0, 122).addBox(-10.0F, 0.0F, 18.0F, 18.0F, 13.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(0, 105).addBox(-12.0F, -12.0F, 4.0F, 22.0F, 8.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(0, 74).addBox(-11.0F, -25.0F, 1.0F, 20.0F, 10.0F, 21.0F, new CubeDeformation(0.0F)), PartPose.offset(8.5F, -8.5F, -16.0F));

		PartDefinition cube_r1 = Head.addOrReplaceChild("cube_r1", CubeListBuilder.create().texOffs(160, 137).addBox(-1.5F, -5.0F, -5.0F, 3.0F, 10.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-12.25F, 0.0F, 13.0F, 0.2823F, -0.3786F, -0.1068F));

		PartDefinition cube_r2 = Head.addOrReplaceChild("cube_r2", CubeListBuilder.create().texOffs(185, 26).mirror().addBox(-0.5F, -8.0F, 2.0F, 2.0F, 7.0F, 5.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(-12.75F, -5.75F, 10.75F, -0.6481F, -0.4324F, -0.1816F));

		PartDefinition cube_r3 = Head.addOrReplaceChild("cube_r3", CubeListBuilder.create().texOffs(150, 116).addBox(-3.0F, -20.0F, -15.0F, 6.0F, 13.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 20.0F, 5.0F, -0.5672F, 0.0F, 0.0F));

		PartDefinition cube_r4 = Head.addOrReplaceChild("cube_r4", CubeListBuilder.create().texOffs(185, 26).addBox(-1.5F, -8.0F, 2.0F, 2.0F, 7.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.75F, -5.75F, 10.75F, -0.6481F, 0.4324F, 0.1816F));

		PartDefinition cube_r5 = Head.addOrReplaceChild("cube_r5", CubeListBuilder.create().texOffs(156, 19).addBox(-1.5F, -5.0F, -5.0F, 3.0F, 10.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.25F, 0.0F, 13.0F, 0.2823F, 0.3786F, 0.1068F));

		PartDefinition cube_r6 = Head.addOrReplaceChild("cube_r6", CubeListBuilder.create().texOffs(160, 157).addBox(-0.5221F, -2.3994F, -0.5434F, 0.0F, 4.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.0468F, 13.2268F, 0.6697F, 0.1745F, 0.1309F, 0.0F));

		PartDefinition cube_r7 = Head.addOrReplaceChild("cube_r7", CubeListBuilder.create().texOffs(80, 163).addBox(0.5221F, -2.3994F, -0.5434F, 0.0F, 4.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.0468F, 13.2268F, 0.6697F, 0.1745F, -0.1309F, 0.0F));

		PartDefinition Glaseas = Head.addOrReplaceChild("Glaseas", CubeListBuilder.create().texOffs(173, 90).addBox(9.0F, -6.0F, -1.0F, 2.0F, 8.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(144, 23).addBox(2.0F, -6.0F, -1.0F, 2.0F, 8.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(151, 90).addBox(2.0F, 2.0F, -1.0F, 9.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(158, 15).addBox(-4.0F, -3.0F, -0.5F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(150, 137).addBox(-6.0F, -6.0F, -1.0F, 2.0F, 8.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(136, 116).addBox(-11.0F, -6.0F, -1.0F, 5.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(8, 170).addBox(-13.0F, -6.0F, -1.0F, 2.0F, 8.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(151, 94).addBox(-13.0F, 2.0F, -1.0F, 9.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(40, 144).addBox(4.0F, -6.0F, -1.0F, 5.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(122, 169).addBox(9.0F, -6.0F, 1.0F, 2.0F, 5.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(156, 39).addBox(9.0F, -6.0F, 7.0F, 2.0F, 3.0F, 12.0F, new CubeDeformation(0.0F))
		.texOffs(158, 0).addBox(-13.0F, -6.0F, 7.0F, 2.0F, 3.0F, 12.0F, new CubeDeformation(0.0F))
		.texOffs(138, 169).addBox(-13.0F, -6.0F, 1.0F, 2.0F, 5.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.5F, 0.0F));

		PartDefinition cube_r8 = Glaseas.addOrReplaceChild("cube_r8", CubeListBuilder.create().texOffs(0, 170).addBox(-11.0F, -6.0F, 17.0F, 2.0F, 8.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(16, 170).addBox(10.5F, -6.0F, 17.0F, 2.0F, 8.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.75F, 3.25F, 1.25F, 0.1745F, 0.0F, 0.0F));

		PartDefinition Jaw = Head.addOrReplaceChild("Jaw", CubeListBuilder.create(), PartPose.offset(-1.0F, 10.25F, 17.25F));

		PartDefinition cube_r9 = Jaw.addOrReplaceChild("cube_r9", CubeListBuilder.create().texOffs(227, 0).addBox(-3.0F, -0.1105F, -0.8784F, 6.0F, 0.0F, 17.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 6.35F, -13.25F, 0.2182F, 0.0F, 0.0F));

		PartDefinition cube_r10 = Jaw.addOrReplaceChild("cube_r10", CubeListBuilder.create().texOffs(92, 0).addBox(-8.0F, -0.1105F, -0.8784F, 16.0F, 2.0F, 17.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 11.5F, -9.25F, 0.6981F, 0.0F, 0.0F));

		PartDefinition cube_r11 = Jaw.addOrReplaceChild("cube_r11", CubeListBuilder.create().texOffs(80, 148).addBox(-8.0F, -2.0F, -9.0F, 16.0F, 7.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(92, 19).addBox(-8.0F, -6.0F, -8.0F, 16.0F, 11.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 8.75F, -7.25F, 0.2182F, 0.0F, 0.0F));

		PartDefinition cube_r12 = Jaw.addOrReplaceChild("cube_r12", CubeListBuilder.create().texOffs(0, 144).addBox(-2.5F, -5.5F, -18.0F, 0.0F, 6.0F, 20.0F, new CubeDeformation(0.0F))
		.texOffs(102, 122).addBox(-2.5F, -0.5F, -17.0F, 5.0F, 7.0F, 19.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.5F, -1.75F, -1.25F, 0.7024F, -0.1002F, -0.0844F));

		PartDefinition cube_r13 = Jaw.addOrReplaceChild("cube_r13", CubeListBuilder.create().texOffs(136, 90).addBox(2.5F, -5.5F, -18.0F, 0.0F, 6.0F, 20.0F, new CubeDeformation(0.0F))
		.texOffs(54, 122).addBox(-2.5F, -0.5F, -17.0F, 5.0F, 7.0F, 19.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.5F, -1.75F, -1.25F, 0.7024F, 0.1002F, 0.0844F));

		PartDefinition cube_r14 = Jaw.addOrReplaceChild("cube_r14", CubeListBuilder.create().texOffs(201, 42).addBox(5.0F, -2.0F, -10.0F, 4.0F, 9.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(228, 42).addBox(-9.0F, -2.0F, -10.0F, 4.0F, 9.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 9.0F, -7.0F, 0.1745F, 0.0F, 0.0F));

		PartDefinition cube_r15 = Jaw.addOrReplaceChild("cube_r15", CubeListBuilder.create().texOffs(40, 148).addBox(5.0F, -5.0F, -10.0F, 4.0F, 8.0F, 16.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, 7.0F, -4.0F, 0.7026F, 0.2035F, 0.0903F));

		PartDefinition cube_r16 = Jaw.addOrReplaceChild("cube_r16", CubeListBuilder.create().texOffs(146, 56).addBox(-9.0F, -5.0F, -10.0F, 4.0F, 8.0F, 16.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.0F, 7.0F, -4.0F, 0.7026F, -0.2035F, -0.0903F));

		PartDefinition cube_r17 = Jaw.addOrReplaceChild("cube_r17", CubeListBuilder.create().texOffs(124, 23).addBox(-3.0F, 13.0F, -8.0F, 6.0F, 5.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(128, 148).addBox(-5.0F, -2.0F, -10.0F, 10.0F, 15.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 9.75F, -7.25F, 0.0873F, 0.0F, 0.0F));

		PartDefinition Body = The_grandmaster.addOrReplaceChild("Body", CubeListBuilder.create(), PartPose.offset(7.5F, 25.4637F, 14.7367F));

		PartDefinition cube_r18 = Body.addOrReplaceChild("cube_r18", CubeListBuilder.create().texOffs(0, 187).mirror().addBox(-17.0F, -45.0F, 10.0F, 34.0F, 45.0F, 24.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(0.0F, 40.0363F, 6.2633F, 0.7418F, 0.0F, 0.0F));

		PartDefinition cube_r19 = Body.addOrReplaceChild("cube_r19", CubeListBuilder.create().texOffs(104, 197).addBox(-8.0F, -61.0F, 13.0F, 17.0F, 25.0F, 18.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 42.0363F, 9.2633F, 0.7418F, 0.0F, 0.0F));

		PartDefinition Hand_1 = The_grandmaster.addOrReplaceChild("Hand_1", CubeListBuilder.create().texOffs(182, 172).addBox(-6.1193F, -26.6593F, -31.7203F, 13.0F, 13.0F, 24.0F, new CubeDeformation(0.0F))
		.texOffs(206, 139).addBox(-5.1193F, -25.6593F, -45.7203F, 11.0F, 11.0F, 14.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(22.0073F, 25.0977F, 15.1854F, -0.3927F, 0.0F, 2.0944F));

		PartDefinition cube_r20 = Hand_1.addOrReplaceChild("cube_r20", CubeListBuilder.create().texOffs(162, 209).addBox(17.0F, -14.0F, 9.0F, 15.0F, 15.0F, 32.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-24.1193F, -30.6593F, -21.7203F, -1.1345F, 0.0F, 0.0F));

		PartDefinition Finger3 = Hand_1.addOrReplaceChild("Finger3", CubeListBuilder.create(), PartPose.offset(3.7195F, -23.4108F, -43.3656F));

		PartDefinition cube_r21 = Finger3.addOrReplaceChild("cube_r21", CubeListBuilder.create().texOffs(182, 179).addBox(-2.0578F, 5.7014F, -10.9249F, 3.0F, 1.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.363F, -2.7939F, -7.2868F, -0.1996F, 0.1317F, -2.5328F));

		PartDefinition cube_r22 = Finger3.addOrReplaceChild("cube_r22", CubeListBuilder.create().texOffs(222, 178).addBox(-3.4422F, -0.6008F, 0.436F, 7.0F, 7.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.863F, -2.7939F, -7.2868F, 0.9349F, 0.1317F, -2.5328F));

		PartDefinition cube_r23 = Finger3.addOrReplaceChild("cube_r23", CubeListBuilder.create().texOffs(236, 88).addBox(-2.0578F, 1.7014F, -7.9249F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.863F, -2.7939F, -7.2868F, -0.1996F, 0.1317F, -2.5328F));

		PartDefinition cube_r24 = Finger3.addOrReplaceChild("cube_r24", CubeListBuilder.create().texOffs(226, 125).addBox(-2.912F, -0.3903F, -4.6264F, 6.0F, 5.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.863F, -2.7939F, -7.2868F, 0.324F, 0.1317F, -2.5328F));

		PartDefinition Finger2 = Hand_1.addOrReplaceChild("Finger2", CubeListBuilder.create(), PartPose.offset(-3.3343F, -21.4901F, -44.4826F));

		PartDefinition cube_r25 = Finger2.addOrReplaceChild("cube_r25", CubeListBuilder.create().texOffs(226, 125).addBox(-2.912F, -0.3903F, -4.6264F, 6.0F, 5.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0833F, -4.7146F, -6.1698F, 0.3147F, 0.1437F, 2.3542F));

		PartDefinition cube_r26 = Finger2.addOrReplaceChild("cube_r26", CubeListBuilder.create().texOffs(180, 178).addBox(-1.0578F, 4.7014F, -11.9249F, 3.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0833F, -5.4646F, -6.1698F, -0.2089F, 0.1437F, 2.3542F));

		PartDefinition cube_r27 = Finger2.addOrReplaceChild("cube_r27", CubeListBuilder.create().texOffs(236, 88).addBox(-2.0578F, 1.7014F, -7.9249F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0833F, -4.7146F, -6.1698F, -0.2089F, 0.1437F, 2.3542F));

		PartDefinition cube_r28 = Finger2.addOrReplaceChild("cube_r28", CubeListBuilder.create().texOffs(222, 178).addBox(-3.4422F, -0.6008F, 0.436F, 7.0F, 7.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0833F, -4.7146F, -6.1698F, 0.9255F, 0.1437F, 2.3542F));

		PartDefinition Finger1 = Hand_1.addOrReplaceChild("Finger1", CubeListBuilder.create(), PartPose.offset(2.1562F, -16.7626F, -42.3623F));

		PartDefinition cube_r29 = Finger1.addOrReplaceChild("cube_r29", CubeListBuilder.create().texOffs(226, 125).addBox(19.0F, -6.0F, -8.0F, 6.0F, 5.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-21.7755F, 10.1033F, -8.358F, 0.2618F, -0.1745F, 0.0F));

		PartDefinition cube_r30 = Finger1.addOrReplaceChild("cube_r30", CubeListBuilder.create().texOffs(222, 178).addBox(18.0F, -7.0F, 1.0F, 7.0F, 7.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-21.2755F, 10.1033F, -8.358F, 0.8727F, -0.1745F, 0.0F));

		PartDefinition cube_r31 = Finger1.addOrReplaceChild("cube_r31", CubeListBuilder.create().texOffs(180, 178).addBox(20.0F, -1.0F, -18.0F, 3.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-21.2755F, 13.1033F, -8.608F, -0.2618F, -0.1745F, 0.0F));

		PartDefinition cube_r32 = Finger1.addOrReplaceChild("cube_r32", CubeListBuilder.create().texOffs(236, 88).addBox(19.0F, -5.0F, -14.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-20.7755F, 13.6033F, -8.608F, -0.2618F, -0.1745F, 0.0F));

		PartDefinition Hand_2 = The_grandmaster.addOrReplaceChild("Hand_2", CubeListBuilder.create().texOffs(182, 172).mirror().addBox(-6.8807F, -26.6593F, -31.7203F, 13.0F, 13.0F, 24.0F, new CubeDeformation(0.0F)).mirror(false)
		.texOffs(206, 139).mirror().addBox(-5.8807F, -25.6593F, -45.7203F, 11.0F, 11.0F, 14.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(-7.0073F, 25.0977F, 15.1854F, -0.3927F, 0.0F, -2.0944F));

		PartDefinition cube_r33 = Hand_2.addOrReplaceChild("cube_r33", CubeListBuilder.create().texOffs(162, 209).mirror().addBox(-32.0F, -14.0F, 9.0F, 15.0F, 15.0F, 32.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(24.1193F, -30.6593F, -21.7203F, -1.1345F, 0.0F, 0.0F));

		PartDefinition Finger7 = Hand_2.addOrReplaceChild("Finger7", CubeListBuilder.create(), PartPose.offset(-3.7195F, -23.4108F, -43.3656F));

		PartDefinition cube_r34 = Finger7.addOrReplaceChild("cube_r34", CubeListBuilder.create().texOffs(182, 179).mirror().addBox(-0.9422F, 5.7014F, -10.9249F, 3.0F, 1.0F, 9.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(-3.363F, -2.7939F, -7.2868F, -0.1996F, -0.1317F, 2.5328F));

		PartDefinition cube_r35 = Finger7.addOrReplaceChild("cube_r35", CubeListBuilder.create().texOffs(222, 178).mirror().addBox(-3.5578F, -0.6008F, 0.436F, 7.0F, 7.0F, 10.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(-3.863F, -2.7939F, -7.2868F, 0.9349F, -0.1317F, 2.5328F));

		PartDefinition cube_r36 = Finger7.addOrReplaceChild("cube_r36", CubeListBuilder.create().texOffs(236, 88).mirror().addBox(-1.9422F, 1.7014F, -7.9249F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(-3.863F, -2.7939F, -7.2868F, -0.1996F, -0.1317F, 2.5328F));

		PartDefinition cube_r37 = Finger7.addOrReplaceChild("cube_r37", CubeListBuilder.create().texOffs(226, 125).mirror().addBox(-3.088F, -0.3903F, -4.6264F, 6.0F, 5.0F, 9.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(-3.863F, -2.7939F, -7.2868F, 0.324F, -0.1317F, 2.5328F));

		PartDefinition Finger8 = Hand_2.addOrReplaceChild("Finger8", CubeListBuilder.create(), PartPose.offset(3.3343F, -21.4901F, -44.4826F));

		PartDefinition cube_r38 = Finger8.addOrReplaceChild("cube_r38", CubeListBuilder.create().texOffs(226, 125).mirror().addBox(-3.088F, -0.3903F, -4.6264F, 6.0F, 5.0F, 9.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(1.0833F, -4.7146F, -6.1698F, 0.3147F, -0.1437F, -2.3542F));

		PartDefinition cube_r39 = Finger8.addOrReplaceChild("cube_r39", CubeListBuilder.create().texOffs(180, 178).mirror().addBox(-1.9422F, 4.7014F, -11.9249F, 3.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(1.0833F, -5.4646F, -6.1698F, -0.2089F, -0.1437F, -2.3542F));

		PartDefinition cube_r40 = Finger8.addOrReplaceChild("cube_r40", CubeListBuilder.create().texOffs(236, 88).mirror().addBox(-1.9422F, 1.7014F, -7.9249F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(1.0833F, -4.7146F, -6.1698F, -0.2089F, -0.1437F, -2.3542F));

		PartDefinition cube_r41 = Finger8.addOrReplaceChild("cube_r41", CubeListBuilder.create().texOffs(222, 178).mirror().addBox(-3.5578F, -0.6008F, 0.436F, 7.0F, 7.0F, 10.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(1.0833F, -4.7146F, -6.1698F, 0.9255F, -0.1437F, -2.3542F));

		PartDefinition Finger9 = Hand_2.addOrReplaceChild("Finger9", CubeListBuilder.create(), PartPose.offset(-2.1562F, -16.7626F, -42.3623F));

		PartDefinition cube_r42 = Finger9.addOrReplaceChild("cube_r42", CubeListBuilder.create().texOffs(226, 125).mirror().addBox(-25.0F, -6.0F, -8.0F, 6.0F, 5.0F, 9.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(21.7755F, 10.1033F, -8.358F, 0.2618F, 0.1745F, 0.0F));

		PartDefinition cube_r43 = Finger9.addOrReplaceChild("cube_r43", CubeListBuilder.create().texOffs(222, 178).mirror().addBox(-25.0F, -7.0F, 1.0F, 7.0F, 7.0F, 10.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(21.2755F, 10.1033F, -8.358F, 0.8727F, 0.1745F, 0.0F));

		PartDefinition cube_r44 = Finger9.addOrReplaceChild("cube_r44", CubeListBuilder.create().texOffs(180, 178).mirror().addBox(-23.0F, -1.0F, -18.0F, 3.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(21.2755F, 13.1033F, -8.608F, -0.2618F, 0.1745F, 0.0F));

		PartDefinition cube_r45 = Finger9.addOrReplaceChild("cube_r45", CubeListBuilder.create().texOffs(236, 88).mirror().addBox(-23.0F, -5.0F, -14.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)).mirror(false), PartPose.offsetAndRotation(20.7755F, 13.6033F, -8.608F, -0.2618F, 0.1745F, 0.0F));

		return LayerDefinition.create(meshdefinition, 256, 256);
	}

	@Override
	public void setupAnim(GrandmasterRenderState state) {
		super.setupAnim(state);
		this.idle.apply(state.idle, state.ageInTicks);
	}

	/** Height of the idle bob (model pixels, up) at {@code ageInTicks}: 0 to 3 and back, twice every two seconds. */
	public static float bob(float ageInTicks) {
		float t = (ageInTicks / 20.0F) % 1.0F; // the bob repeats every second
		return 3.0F * (t < 0.5F ? t / 0.5F : (1.0F - t) / 0.5F);
	}
}
