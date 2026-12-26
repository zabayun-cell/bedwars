package dev.ugen;

import net.minecraft.core.Direction;

enum BlockFace {
    NORTH(Direction.NORTH), SOUTH(Direction.SOUTH), EAST(Direction.EAST), WEST(Direction.WEST),
    UP(Direction.UP), DOWN(Direction.DOWN);

    final Direction dir;
    BlockFace(Direction dir) { this.dir = dir; }
    int getModX() { return dir.getStepX(); }
    int getModZ() { return dir.getStepZ(); }
}
