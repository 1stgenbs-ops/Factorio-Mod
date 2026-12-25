package ferroworks.core.circuit;

import java.util.ArrayList;
import java.util.List;

/**
 * Names of signals. An item is its own name, a fluid is {@code fluid:} and its name, and a virtual signal starts with
 * {@code signal:}. Each signal carries a signed 32-bit number, and all of one kind on one network are added up.
 */
public final class Signals {
    private Signals() {}

    public static final String FLUID = "fluid:", VIRTUAL = "signal:";
    /** Stands for every signal, in arithmetic and decider combinators. */
    public static final String EACH = "signal:each";
    /** True when any signal meets the condition. */
    public static final String ANYTHING = "signal:anything";
    /** True when there is at least one signal and every signal meets the condition. */
    public static final String EVERYTHING = "signal:everything";
    /** All virtual signals, in the order of the list on the screens. */
    public static final List<String> VIRTUALS;

    static {
        List<String> v = new ArrayList<>();
        for (int i = 0; i < 10; i++) v.add(VIRTUAL + i);
        for (char c = 'a'; c <= 'z'; c++) v.add(VIRTUAL + c);
        for (String c : List.of("red", "green", "blue", "yellow", "pink", "cyan", "white", "grey", "black")) v.add(VIRTUAL + c);
        v.add(EACH);
        v.add(ANYTHING);
        v.add(EVERYTHING);
        VIRTUALS = List.copyOf(v);
    }

    public static String fluid(String name) {
        return FLUID + name;
    }

    public static boolean isFluid(String signal) {
        return signal.startsWith(FLUID);
    }

    public static boolean isVirtual(String signal) {
        return signal.startsWith(VIRTUAL);
    }

    public static boolean isSpecial(String signal) {
        return signal.equals(EACH) || signal.equals(ANYTHING) || signal.equals(EVERYTHING);
    }

    /** The name without its prefix, for showing it. */
    public static String plain(String signal) {
        if (isFluid(signal)) return signal.substring(FLUID.length());
        if (isVirtual(signal)) return signal.substring(VIRTUAL.length());
        return signal;
    }
}
