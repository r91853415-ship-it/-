package dev.sonicexe.client;

import dev.sonicexe.SonicExeMod;
import dev.sonicexe.entity.SonicExeEntity;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D-модель Sonic.exe: тощий, длиннорукий, с кристальными иглами, огромными глазами и пастью.
 * Все анимации считаются в коде (без внешних библиотек): ходьба, дыхание, подёргивания,
 * замах когтями, присед перед рывком, "шар" в Spin Dash и яростный рёв.
 * Состояние берётся из SonicExeEntity#getAnim(): 0 охота, 1 заряд рывка, 2 рывок, 3 ярость, 4 хохот, 5 глитч.
 */
public class SonicExeModel extends EntityModel<SonicExeEntity> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(new Identifier(SonicExeMod.MOD_ID, "sonic_exe"), "main");

    private static final float PI = (float) Math.PI;
    private static final float DEG = PI / 180f;

    private final ModelPart root, all, body, head, jaw, earL, earR, armL, armR, foreL, foreR, handL, handR,
            legL, legR, shinL, shinR, footL, footR, tail, shL, shR;
    private final ModelPart[] quills = new ModelPart[5];
    private final ModelPart[] backSpikes = new ModelPart[2];
    private final List<ModelPart> posable = new ArrayList<>();

    public SonicExeModel(ModelPart root) {
        this.root = root;
        all = root.getChild("all");
        body = all.getChild("body");
        head = body.getChild("head");
        jaw = head.getChild("jaw");
        earL = head.getChild("earL");
        earR = head.getChild("earR");
        for (int i = 0; i < 5; i++) quills[i] = head.getChild("q" + i);
        for (int i = 0; i < 2; i++) backSpikes[i] = body.getChild("bs" + i);
        tail = body.getChild("tail");
        shL = body.getChild("shL");
        shR = body.getChild("shR");
        armL = body.getChild("armL");
        armR = body.getChild("armR");
        foreL = armL.getChild("foreL");
        foreR = armR.getChild("foreR");
        handL = foreL.getChild("handL");
        handR = foreR.getChild("handR");
        legL = all.getChild("legL");
        legR = all.getChild("legR");
        shinL = legL.getChild("shinL");
        shinR = legR.getChild("shinR");
        footL = shinL.getChild("footL");
        footR = shinR.getChild("footR");

        posable.add(all); posable.add(body); posable.add(head); posable.add(jaw);
        posable.add(earL); posable.add(earR); posable.add(tail);
        posable.add(armL); posable.add(armR); posable.add(foreL); posable.add(foreR);
        posable.add(handL); posable.add(handR);
        posable.add(legL); posable.add(legR); posable.add(shinL); posable.add(shinR);
        posable.add(footL); posable.add(footR); posable.add(shL); posable.add(shR);
        for (ModelPart q : quills) posable.add(q);
        for (ModelPart s : backSpikes) posable.add(s);
    }

    private static ModelPartData part(ModelPartData parent, String name, int u, int v,
                                      float x, float y, float z, float w, float h, float d,
                                      float px, float py, float pz, float rx, float ry, float rz) {
        return parent.addChild(name,
                ModelPartBuilder.create().uv(u, v).cuboid(x, y, z, w, h, d),
                ModelTransform.of(px, py, pz, rx, ry, rz));
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData md = new ModelData();
        ModelPartData r = md.getRoot();
        // "all" -- бёдра; земля на y=24, ноги длиной 11
        ModelPartData all = r.addChild("all", ModelPartBuilder.create(), ModelTransform.pivot(0f, 13f, 0f));
        ModelPartData p_body = part(all, "body", 32, 0, -3.5f, -9f, -2f, 7f, 9f, 4f, 0f, 0f, 0f, 0f, 0f, 0f);
        ModelPartData p_head = part(p_body, "head", 0, 0, -4f, -8f, -4f, 8f, 8f, 8f, 0f, -9f, 0f, 0f, 0f, 0f);
        ModelPartData p_muzzle = part(p_head, "muzzle", 70, 25, -2.5f, 0f, -7f, 5f, 3f, 3f, 0f, -3f, 0f, 0f, 0f, 0f);
        ModelPartData p_nose = part(p_muzzle, "nose", 94, 33, -1f, -0.8f, -7.8f, 2f, 2f, 2f, 0f, 0f, 0f, 0f, 0f, 0f);
        ModelPartData p_jaw = part(p_head, "jaw", 86, 25, -2.5f, 0f, -4f, 5f, 2f, 4f, 0f, -0.5f, -3f, 0f, 0f, 0f);
        ModelPartData p_earL = part(p_head, "earL", 40, 33, -1.5f, -4f, -0.5f, 3f, 4f, 1f, 3.2f, -8f, -0.5f, 0f, 0f, 0.3f);
        ModelPartData p_earR = part(p_head, "earR", 48, 33, -1.5f, -4f, -0.5f, 3f, 4f, 1f, -3.2f, -8f, -0.5f, 0f, 0f, -0.3f);
        ModelPartData p_q0 = part(p_head, "q0", 54, 0, -1.5f, -1.5f, 0f, 3f, 3f, 9f, 0f, -6f, 3.5f, 0.45f, 0f, 0f);
        ModelPartData p_q1 = part(p_head, "q1", 78, 0, -1.5f, -1.5f, 0f, 3f, 3f, 9f, -2.5f, -4.5f, 3.5f, 0.15f, -0.35f, 0f);
        ModelPartData p_q2 = part(p_head, "q2", 102, 0, -1.5f, -1.5f, 0f, 3f, 3f, 9f, 2.5f, -4.5f, 3.5f, 0.15f, 0.35f, 0f);
        ModelPartData p_q3 = part(p_head, "q3", 44, 16, -1f, -1f, 0f, 2f, 2f, 6f, -3f, -2f, 3.5f, -0.1f, -0.6f, 0f);
        ModelPartData p_q4 = part(p_head, "q4", 60, 16, -1f, -1f, 0f, 2f, 2f, 6f, 3f, -2f, 3.5f, -0.1f, 0.6f, 0f);
        ModelPartData p_cheekL = part(p_head, "cheekL", 56, 33, -1f, -1f, -3f, 2f, 2f, 3f, 4f, -2.5f, -1f, 0f, -0.6f, 0f);
        ModelPartData p_cheekR = part(p_head, "cheekR", 66, 33, -1f, -1f, -3f, 2f, 2f, 3f, -4f, -2.5f, -1f, 0f, 0.6f, 0f);
        ModelPartData p_bs0 = part(p_body, "bs0", 76, 16, -1f, -1f, 0f, 2f, 2f, 6f, -1.5f, -6.5f, 2f, 0.7f, 0f, 0f);
        ModelPartData p_bs1 = part(p_body, "bs1", 92, 16, -1f, -1f, 0f, 2f, 2f, 6f, 1.5f, -4f, 2f, 0.5f, 0f, 0f);
        ModelPartData p_tail = part(p_body, "tail", 24, 25, -1f, -1f, 0f, 2f, 2f, 5f, 0f, -1.5f, 2f, 0.6f, 0f, 0f);
        ModelPartData p_shL = part(p_body, "shL", 38, 25, -1f, -5f, -1f, 2f, 5f, 2f, 4.2f, -8.5f, 0f, 0f, 0f, 0.7f);
        ModelPartData p_shR = part(p_body, "shR", 46, 25, -1f, -5f, -1f, 2f, 5f, 2f, -4.2f, -8.5f, 0f, 0f, 0f, -0.7f);
        ModelPartData p_chest = part(p_body, "chest", 76, 33, -1.5f, -1.5f, -2f, 3f, 3f, 2f, 0f, -5f, -2f, -0.3f, 0f, 0f);
        ModelPartData p_armR = part(p_body, "armR", 54, 25, -1f, 0f, -1f, 2f, 5f, 2f, -4.5f, -8f, 0f, 0f, 0f, 0f);
        ModelPartData p_foreR = part(p_armR, "foreR", 108, 16, -1f, 0f, -1f, 2f, 6f, 2f, 0f, 5f, 0f, 0f, 0f, 0f);
        ModelPartData p_handR = part(p_foreR, "handR", 104, 25, -1.5f, 0f, -1.5f, 3f, 3f, 3f, 0f, 6f, 0f, 0f, 0f, 0f);
        ModelPartData p_clawR0 = part(p_handR, "clawR0", 102, 33, -0.5f, 0f, -0.5f, 1f, 3f, 1f, -1f, 3f, -1f, -0.3f, 0f, 0f);
        ModelPartData p_clawR1 = part(p_handR, "clawR1", 106, 33, -0.5f, 0f, -0.5f, 1f, 3f, 1f, 0f, 3f, -1f, -0.3f, 0f, 0f);
        ModelPartData p_clawR2 = part(p_handR, "clawR2", 110, 33, -0.5f, 0f, -0.5f, 1f, 3f, 1f, 1f, 3f, -1f, -0.3f, 0f, 0f);
        ModelPartData p_fcR = part(p_foreR, "fcR", 86, 33, -0.5f, 0f, -0.5f, 1f, 4f, 1f, -1.2f, 1.5f, 0f, 0f, 0f, 0.5f);
        ModelPartData p_armL = part(p_body, "armL", 62, 25, -1f, 0f, -1f, 2f, 5f, 2f, 4.5f, -8f, 0f, 0f, 0f, 0f);
        ModelPartData p_foreL = part(p_armL, "foreL", 116, 16, -1f, 0f, -1f, 2f, 6f, 2f, 0f, 5f, 0f, 0f, 0f, 0f);
        ModelPartData p_handL = part(p_foreL, "handL", 116, 25, -1.5f, 0f, -1.5f, 3f, 3f, 3f, 0f, 6f, 0f, 0f, 0f, 0f);
        ModelPartData p_clawL0 = part(p_handL, "clawL0", 114, 33, -0.5f, 0f, -0.5f, 1f, 3f, 1f, -1f, 3f, -1f, -0.3f, 0f, 0f);
        ModelPartData p_clawL1 = part(p_handL, "clawL1", 118, 33, -0.5f, 0f, -0.5f, 1f, 3f, 1f, 0f, 3f, -1f, -0.3f, 0f, 0f);
        ModelPartData p_clawL2 = part(p_handL, "clawL2", 122, 33, -0.5f, 0f, -0.5f, 1f, 3f, 1f, 1f, 3f, -1f, -0.3f, 0f, 0f);
        ModelPartData p_fcL = part(p_foreL, "fcL", 90, 33, -0.5f, 0f, -0.5f, 1f, 4f, 1f, 1.2f, 1.5f, 0f, 0f, 0f, -0.5f);
        ModelPartData p_legR = part(all, "legR", 0, 25, -1.5f, 0f, -1.5f, 3f, 5f, 3f, -2f, 0f, 0f, 0f, 0f, 0f);
        ModelPartData p_shinR = part(p_legR, "shinR", 0, 33, -1f, 0f, -1f, 2f, 4f, 2f, 0f, 5f, 0f, 0f, 0f, 0f);
        ModelPartData p_footR = part(p_shinR, "footR", 0, 16, -2f, 0f, -5f, 4f, 2f, 7f, 0f, 4f, 0f, 0f, 0f, 0f);
        ModelPartData p_kcR = part(p_legR, "kcR", 8, 33, -1f, -1f, -4f, 2f, 2f, 4f, 0f, 4.5f, -1.5f, 0.3f, 0f, 0f);
        ModelPartData p_legL = part(all, "legL", 12, 25, -1.5f, 0f, -1.5f, 3f, 5f, 3f, 2f, 0f, 0f, 0f, 0f, 0f);
        ModelPartData p_shinL = part(p_legL, "shinL", 20, 33, -1f, 0f, -1f, 2f, 4f, 2f, 0f, 5f, 0f, 0f, 0f, 0f);
        ModelPartData p_footL = part(p_shinL, "footL", 22, 16, -2f, 0f, -5f, 4f, 2f, 7f, 0f, 4f, 0f, 0f, 0f, 0f);
        ModelPartData p_kcL = part(p_legL, "kcL", 28, 33, -1f, -1f, -4f, 2f, 2f, 4f, 0f, 4.5f, -1.5f, 0.3f, 0f, 0f);
        return TexturedModelData.of(md, 128, 128);
    }

    @Override
    public void setAngles(SonicExeEntity e, float limbAngle, float limbDistance, float t, float headYaw, float headPitch) {
        for (ModelPart p : posable) p.resetTransform();

        int anim = e.getAnim();
        float amp = Math.min(1f, limbDistance * 1.5f);
        float swing = limbAngle * 0.6662f;

        // ---------- базовая поза: дыхание, лёгкий наклон, подёргивания ----------
        float breathe = MathHelper.sin(t * 0.09f);
        body.pitch += 0.2f + breathe * 0.03f + amp * 0.3f;   // сутулая стойка
        head.yaw = headYaw * DEG * 0.9f;
        head.pitch = headPitch * DEG - 0.15f - amp * 0.2f;
        boolean glitch = (e.age % 70) < 3;
        if (glitch) {
            head.roll += MathHelper.sin(t * 13f) * 0.35f;
            body.yaw += MathHelper.sin(t * 17f) * 0.12f;
        }
        float earTwitch = (e.age % 53) < 3 ? MathHelper.sin(t * 2.5f) * 0.4f : 0f;
        earL.roll += earTwitch;
        earR.roll -= earTwitch;
        for (int i = 0; i < quills.length; i++) {
            quills[i].pitch += MathHelper.sin(t * 0.12f + i * 1.3f) * 0.04f - amp * 0.12f;
            quills[i].yaw += MathHelper.sin(t * 0.1f + i * 2.1f) * 0.03f;
        }
        for (int i = 0; i < backSpikes.length; i++) {
            backSpikes[i].pitch += MathHelper.sin(t * 0.14f + i) * 0.05f;
        }
        shL.roll += MathHelper.sin(t * 0.11f) * 0.06f - amp * 0.12f;
        shR.roll -= MathHelper.sin(t * 0.11f + 1f) * 0.06f - amp * 0.12f;
        tail.yaw += MathHelper.sin(t * 0.2f + swing) * 0.3f;
        tail.pitch += amp * 0.25f;
        jaw.pitch += 0.12f + MathHelper.sin(t * 0.35f) * 0.05f;

        // ---------- ходьба ----------
        legL.pitch = MathHelper.cos(swing) * 1.35f * amp;
        legR.pitch = MathHelper.cos(swing + PI) * 1.35f * amp;
        shinL.pitch = Math.max(0f, MathHelper.sin(swing)) * 1.7f * amp;
        shinR.pitch = Math.max(0f, MathHelper.sin(swing + PI)) * 1.7f * amp;
        footL.pitch = -(legL.pitch + shinL.pitch) * 0.6f;
        footR.pitch = -(legR.pitch + shinR.pitch) * 0.6f;

        armL.pitch = MathHelper.cos(swing + PI) * 1.1f * amp + 0.05f + breathe * 0.03f;
        armR.pitch = MathHelper.cos(swing) * 1.1f * amp + 0.05f - breathe * 0.03f;
        armL.roll = -0.42f - breathe * 0.04f;   // руки разведены, как на арте
        armR.roll = 0.42f + breathe * 0.04f;
        foreL.pitch = -0.35f - amp * 0.9f;
        foreR.pitch = -0.35f - amp * 0.9f;
        handL.pitch = -0.2f;
        handR.pitch = -0.2f;

        // ---------- в воздухе: руки вверх, ноги поджаты ----------
        if (anim == 0 && !e.isOnGround()) {
            armL.pitch = -0.9f; armR.pitch = -0.9f;
            armL.roll = -0.75f; armR.roll = 0.75f;
            legL.pitch = -0.6f; legR.pitch = 0.3f;
            shinL.pitch = 1.2f; shinR.pitch = 0.6f;
        }

        // ---------- атака когтями ----------
        float sw = this.handSwingProgress;
        if (sw > 0f) {
            float s = MathHelper.sin(sw * PI);
            armR.pitch = -2.2f * s;
            armR.roll = 0.5f * s;
            foreR.pitch = -0.2f - 0.5f * s;
            body.yaw += MathHelper.sin(MathHelper.sqrt(sw) * PI * 2f) * 0.25f;
            jaw.pitch += 0.7f * s;
            head.pitch -= 0.15f * s;
        }

        // ---------- особые состояния ----------
        switch (anim) {
            case 1 -> {          // заряд Spin Dash: присед, дрожь, руки назад
                all.pivotY += 3f;
                all.pivotX += MathHelper.sin(t * 2.6f) * 0.45f;
                legL.pitch = -0.95f; legR.pitch = -0.95f;
                shinL.pitch = 1.55f; shinR.pitch = 1.55f;
                footL.pitch = -0.6f; footR.pitch = -0.6f;
                body.pitch = 0.55f;
                head.pitch = headPitch * DEG + 0.1f;
                armL.pitch = 1.25f; armR.pitch = 1.25f;
                armL.roll = -0.3f; armR.roll = 0.3f;
                foreL.pitch = -0.3f; foreR.pitch = -0.3f;
                jaw.pitch = 0.5f + MathHelper.sin(t * 2f) * 0.1f;
                for (ModelPart q : quills) q.pitch += 0.2f;
            }
            case 2 -> {          // Spin Dash: катится шаром
                all.pivotY += 3f;
                all.pitch = t * 1.6f;
                body.pitch = 1.4f;
                head.pitch = 1.0f;
                head.yaw = 0f;
                legL.pitch = -1.9f; legR.pitch = -1.9f;
                shinL.pitch = 2.4f; shinR.pitch = 2.4f;
                footL.pitch = -0.3f; footR.pitch = -0.3f;
                armL.pitch = -1.2f; armR.pitch = -1.2f;
                armL.roll = -0.4f; armR.roll = 0.4f;
                foreL.pitch = -1.6f; foreR.pitch = -1.6f;
                jaw.pitch = 0.2f;
                for (ModelPart q : quills) q.pitch -= 0.35f;
            }
            case 3 -> {          // ярость: рёв, руки в стороны, дрожь
                all.pivotX += MathHelper.sin(t * 2.3f) * 0.6f;
                all.pivotZ += MathHelper.cos(t * 2.9f) * 0.4f;
                body.pitch -= 0.2f;
                head.pitch = headPitch * DEG - 0.4f;
                jaw.pitch = 0.95f + MathHelper.sin(t * 1.7f) * 0.1f;
                armL.pitch = -0.4f; armR.pitch = -0.4f;
                armL.roll = -1.25f + MathHelper.sin(t * 1.9f) * 0.08f;
                armR.roll = 1.25f - MathHelper.sin(t * 1.9f) * 0.08f;
                foreL.pitch = -0.9f; foreR.pitch = -0.9f;
                handL.pitch = -0.5f; handR.pitch = -0.5f;
                legL.roll = -0.2f; legR.roll = 0.2f;
                for (ModelPart q : quills) q.pitch += 0.3f;
                body.yaw += MathHelper.sin(t * 3.3f) * 0.05f;
            }
            case 4 -> {          // издевательский хохот: голова назад, руки в стороны, плечи трясутся
                float shake = MathHelper.sin(t * 1.9f);
                body.pitch = -0.25f + shake * 0.08f;
                head.pitch = -0.75f + shake * 0.12f;
                head.yaw = headYaw * DEG * 0.3f;
                head.roll = MathHelper.sin(t * 0.95f) * 0.15f;
                jaw.pitch = 0.9f + Math.abs(shake) * 0.25f;
                armL.pitch = -0.3f; armR.pitch = -0.3f;
                armL.roll = -1.0f + shake * 0.1f; armR.roll = 1.0f - shake * 0.1f;
                foreL.pitch = -0.5f; foreR.pitch = -0.5f;
                handL.pitch = -0.6f; handR.pitch = -0.6f;
                for (ModelPart q : quills) q.pitch += 0.25f;
                shL.roll += 0.2f; shR.roll -= 0.2f;
            }
            case 5 -> {          // глитч: тело дёргается и "рвётся"
                float j = MathHelper.sin(t * 37f);
                all.pivotX += j * 0.9f;
                all.pivotY += MathHelper.cos(t * 29f) * 0.5f;
                body.yaw += MathHelper.sin(t * 41f) * 0.35f;
                head.roll += MathHelper.sin(t * 53f) * 0.5f;
                head.yaw += MathHelper.cos(t * 47f) * 0.4f;
                armL.roll = -0.9f * Math.abs(j) - 0.2f; armR.roll = 0.9f * Math.abs(j) + 0.2f;
                jaw.pitch = 0.6f + Math.abs(j) * 0.4f;
            }
            default -> { }
        }
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, float red, float green, float blue, float alpha) {
        root.render(matrices, vertices, light, overlay, red, green, blue, alpha);
    }
}
