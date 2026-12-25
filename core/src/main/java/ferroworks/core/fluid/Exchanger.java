package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

/** Turns water into superheated steam with the heat of heat pipes. One unit of water makes ten units of steam. */
public final class Exchanger extends FluidNode {
    /** In thousandths of a unit per tick. */
    private final long most;

    public Exchanger(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        most = proto.watts() / 20 / Heat.JOULES_PER_MILLI;
    }

    @Override
    public void tick(Factory f) {
        Segment water = boxes[0].segment, steam = boxes[1].segment, heat = boxes[2].segment;
        long hot = Heat.above(heat) * 1000 / Heat.JOULES_PER_MILLI;
        long make = Math.min(Math.min(most, hot), Math.min(steam.room(boxes[1].only()), water.amount * 10));
        if (make <= 0) {
            rest(water.amount == 0 ? Status.NO_INPUT : hot == 0 ? Status.TOO_COLD : Status.OUTPUT_FULL);
            return;
        }
        status = Status.WORKING;
        heat.drain((make * Heat.JOULES_PER_MILLI + 999) / 1000);
        steam.fill(boxes[1].only(), make);
        water.drain((make + 9) / 10);
    }

    /** The temperature in front of it. */
    public int degrees() {
        return Heat.degrees(boxes[2].segment);
    }
}
