package com.claudex;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.math.MathHelper;

/** Модель игрока с дополнительными анимациями помощника. */
public class HelperModel extends PlayerEntityModel<HelperEntity> {
    public HelperModel(ModelPart root, boolean thinArms) { super(root, thinArms); }

    @Override
    public void setAngles(HelperEntity e, float limbAngle, float limbDistance, float t, float headYaw, float headPitch) {
        super.setAngles(e, limbAngle, limbDistance, t, headYaw, headPitch);
        switch (e.getAnim()) {
            case HelperEntity.ANIM_WAVE -> { // машет рукой
                rightArm.pitch = -3.0f;
                rightArm.yaw = 0;
                rightArm.roll = 0.3f + MathHelper.sin(t * 0.6f) * 0.5f;
            }
            case HelperEntity.ANIM_CHEER -> { // победа: обе руки вверх
                rightArm.pitch = -2.9f;
                leftArm.pitch = -2.9f;
                rightArm.roll = 0.3f + MathHelper.sin(t * 0.7f) * 0.2f;
                leftArm.roll = -0.3f - MathHelper.sin(t * 0.7f) * 0.2f;
            }
            case HelperEntity.ANIM_LEAP -> { // бросок: руки вперёд, ноги в прыжке
                rightArm.pitch = -1.6f;
                leftArm.pitch = -1.2f;
                rightLeg.pitch = 0.6f;
                leftLeg.pitch = -0.4f;
            }
            case HelperEntity.ANIM_MINE -> { // добыча: наклон корпуса
                body.pitch = 0.3f;
                head.pitch += 0.3f;
            }
            default -> { }
        }
        hat.copyTransform(head);
        jacket.copyTransform(body);
        leftSleeve.copyTransform(leftArm);
        rightSleeve.copyTransform(rightArm);
        leftPants.copyTransform(leftLeg);
        rightPants.copyTransform(rightLeg);
    }
}
