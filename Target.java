package com.claudex;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.tag.BlockTags;

import java.util.Set;

public enum Target {
    WOOD("Дерево", 0.65f, 0.40f, 0.15f),
    FOOD("Еда (животные)", 1.0f, 0.55f, 0.65f),
    COAL("Уголь", 0.35f, 0.35f, 0.35f),
    IRON("Железо", 0.90f, 0.75f, 0.65f),
    COPPER("Медь", 0.90f, 0.50f, 0.25f),
    GOLD("Золото", 1.0f, 0.85f, 0.10f),
    REDSTONE("Редстоун", 1.0f, 0.10f, 0.10f),
    LAPIS("Лазурит", 0.15f, 0.30f, 1.0f),
    DIAMOND("Алмаз", 0.10f, 0.95f, 0.95f),
    EMERALD("Изумруд", 0.10f, 1.0f, 0.30f);

    public final String title;
    public final float r, g, b;

    Target(String title, float r, float g, float b) {
        this.title = title; this.r = r; this.g = g; this.b = b;
    }

    private static final Set<EntityType<?>> ANIMALS = Set.of(
            EntityType.COW, EntityType.PIG, EntityType.SHEEP, EntityType.CHICKEN, EntityType.RABBIT);

    public boolean matchesBlock(BlockState s) {
        return switch (this) {
            case WOOD -> s.isIn(BlockTags.LOGS);
            case COAL -> any(s, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE);
            case IRON -> any(s, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE);
            case COPPER -> any(s, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE);
            case GOLD -> any(s, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE);
            case REDSTONE -> any(s, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE);
            case LAPIS -> any(s, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE);
            case DIAMOND -> any(s, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE);
            case EMERALD -> any(s, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE);
            case FOOD -> false;
        };
    }

    public boolean matchesEntity(Entity e) {
        return this == FOOD && ANIMALS.contains(e.getType());
    }

    private static boolean any(BlockState s, Block... blocks) {
        for (Block b : blocks) if (s.isOf(b)) return true;
        return false;
    }
}
