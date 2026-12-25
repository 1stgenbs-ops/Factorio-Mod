package ferroworks.mod.worldgen;

/** The five abandoned factory ruins, three in the Overworld and two in the Nether, with the size of each one's piece. */
public enum RuinKind {
    ABANDONED_MINING_OUTPOST("abandoned_mining_outpost", false, 9, 9, 7, "mining_outpost", 1),
    RUINED_FACTORY_COMPOUND("ruined_factory_compound", false, 23, 19, 8, "factory_compound", 2),
    RUINED_INDUSTRIAL_PORTAL("ruined_industrial_portal", false, 11, 11, 8, "industrial_portal", 1),
    NETHER_EXTRACTION_BUNKER("nether_extraction_bunker", true, 11, 9, 7, "nether_bunker", 1),
    NETHER_RELAY_PORTAL("nether_relay_portal", true, 13, 11, 8, "nether_relay", 1);

    public final String id;
    public final boolean nether;
    public final int width, depth, height;
    /** The loot table of the chests, {@code ferroworks:chests/<loot>}. */
    public final String loot;
    public final int chests;

    RuinKind(String id, boolean nether, int width, int depth, int height, String loot, int chests) {
        this.id = id;
        this.nether = nether;
        this.width = width;
        this.depth = depth;
        this.height = height;
        this.loot = loot;
        this.chests = chests;
    }

    public static RuinKind byId(String id) {
        for (RuinKind k : values()) if (k.id.equals(id)) return k;
        return null;
    }
}
