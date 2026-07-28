package mindustry.world.blocks.distribution;

import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.world.*;

import static mindustry.Vars.*;

/** Shared drawing helpers for mass driver blocks (item and payload variants). */
public class MassDriverGraphics{

    /** Draws the range circle and, if a matching driver is selected, a dotted link line towards it. */
    public static void drawPlaceLink(Block block, int x, int y, float range){
        Drawf.dashCircle(x * tilesize, y * tilesize, range, Pal.accent);

        //check if a mass driver is selected while placing this driver
        if(!control.input.config.isShown()) return;
        Building selected = control.input.config.getSelected();
        if(selected == null || selected.block != block || !selected.within(x * tilesize, y * tilesize, range)) return;

        //if so, draw a dotted line towards it while it is in range
        float sin = Mathf.absin(Time.time, 6f, 1f);
        Tmp.v1.set(x * tilesize + block.offset, y * tilesize + block.offset).sub(selected.x, selected.y).limit((block.size / 2f + 1) * tilesize + sin + 0.5f);
        float x2 = x * tilesize - Tmp.v1.x, y2 = y * tilesize - Tmp.v1.y,
            x1 = selected.x + Tmp.v1.x, y1 = selected.y + Tmp.v1.y;
        int segs = (int)(selected.dst(x * tilesize, y * tilesize) / tilesize);

        Lines.stroke(4f, Pal.gray);
        Lines.dashLine(x1, y1, x2, y2, segs);
        Lines.stroke(2f, Pal.placing);
        Lines.dashLine(x1, y1, x2, y2, segs);
        Draw.reset();
    }

    /** Draws the driver's range, arrows towards waiting shooters, and an arrow towards its link target. */
    public static void drawConfigureLink(Building build, float range, Iterable<Building> waitingShooters, boolean linkValid, int link){
        float sin = Mathf.absin(Time.time, 6f, 1f);
        Block block = build.block;

        Draw.color(Pal.accent);
        Lines.stroke(1f);
        Drawf.circles(build.x, build.y, (block.size / 2f + 1) * tilesize + sin - 2f, Pal.accent);

        for(var shooter : waitingShooters){
            Drawf.circles(shooter.x, shooter.y, (block.size / 2f + 1) * tilesize + sin - 2f, Pal.place);
            Drawf.arrow(shooter.x, shooter.y, build.x, build.y, block.size * tilesize + sin, 4f + sin, Pal.place);
        }

        if(linkValid){
            Building target = world.build(link);
            Drawf.circles(target.x, target.y, (target.block.size / 2f + 1) * tilesize + sin - 2f, Pal.place);
            Drawf.arrow(build.x, build.y, target.x, target.y, block.size * tilesize + sin, 4f + sin);
        }

        Drawf.dashCircle(build.x, build.y, range, Pal.accent);
    }
}
