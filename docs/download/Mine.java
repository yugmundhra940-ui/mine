import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.*;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Random;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.awt.geom.Point2D;

public class Mine extends JPanel implements ActionListener, KeyListener, MouseListener, MouseMotionListener {
    static final int W = 256, D = 256, H = 40, RW = 384, RH = 200, NB = 28, WATER = 26, BONEB = 27, LAVA = 28, SEA = 11;
    // tools and other items (ids 100+; blocks are 1..NB)
    static final int P = 100, A = 101, S = 102, F = 103, STICK = 104, COAL = 105, IRON = 106, GOLD = 107, DIAMOND = 108,
            IPICK = 109, IAXE = 110, ISHOVEL = 111, DPICK = 112,
            WSWORD = 113, SSWORD = 114, ISWORD = 115, DSWORD = 116,
            PORK = 117, BEEF = 118, MUTTON = 119, CHICK = 120, HMEAT = 121, LEATHER = 122, CARROT = 123, BONE = 124,
            SNOWB = 125, COD = 126, SALMON = 127, TUNA = 128, CLOWN = 129, PUFFER = 130, NI = 131;
    static final double REACH = 5, FAR = 60, SENS = 0.003;

    // mob species
    static final int PIG = 0, COW = 1, SHEEP = 2, CHICKEN = 3, HORSE = 4, WOLF = 5, POLAR = 6, CAT = 7, PANDA = 8, FISH = 9, NT = 10;
    static final double[] MHP = {10, 10, 8, 4, 15, 8, 16, 8, 20, 3};      // max health per species
    static final double[] MW = {0.9, 1.18, 0.9, 0.55, 1.36, 0.8, 1.15, 0.55, 1.2, 0.45};  // model width
    static final double[] MHGT = {0.8, 1.06, 0.85, 0.7, 1.92, 0.8, 1.1, 0.6, 1.2, 0.35};  // model height
    static final int[] FISHC = {0x4B6E9B, 0xC8583C, 0x5A6E8A, 0xF08020, 0xE8D040};

    String[] names = new String[NI];
    int[] col = new int[NI], hard = new int[NI], tool = new int[NI];   // tool = best tool kind (P/A/S) for a block
    int[] drop = new int[NI], minPow = new int[NI];                    // what a block drops, min tool power to get the drop
    int[] kind = new int[NI], pow = new int[NI];                       // for tool items: kind (P/A/S) and mining power
    int n = 1;
    int[] dmg = new int[NI], food = new int[NI];                       // attack damage of items, food value of items

    int[][][] world = new int[W][D][H];                   // [x][y][z], z is up
    int[] inv = new int[NI];                              // how many of each item you own
    int[] slot = new int[9];                              // which item each hotbar slot shows
    double px, py, pz, vz, yaw, pitch, mvx, mvy;          // mvx/mvy = smoothed walking speed
    boolean fwd, back, left, right, turnL, turnR, lookU, lookD, jump, onGround, mining, grab, menu, shiftDown;
    int sel, tx = -1, ty, tz, ax, ay, az, lastKey, progress;
    double fov = 90;                                      // horizontal field of view in degrees ([ and ] change it)
    double hp = 20, hunger = 20, peak, spx, spy, spz;
    int air = 300, drownT;                                // breath: 300 ticks under water, then you start drowning
    int burn, fireT;                                      // ticks of fire left, and the damage timer for it
    int flash, msg, time;
    Robot robot;
    int[][] top = new int[W][D];                          // highest block in each column (for shade)
    int[][][] lm = new int[W][D][H];                      // Glowrock light 0-15

    // camera basis and ray helpers, filled in by render()
    double camFx, camFy, camFz, camRx, camRy, camUx, camUy, camUz, camEx, camEy, camEz, camTanH, camTanV, lastT;
    boolean underwater;
    int[][] itemSpr = new int[NI][];                       // 16x16 sprite of an item, for dropped items

    // items lying on the ground (dropped with G)
    static class Drop {
        double x, y, z, vx, vy, vz;
        int id, n, age;
        Drop(double x, double y, double z, double vx, double vy, double vz, int id, int n) {
            this.x = x; this.y = y; this.z = z; this.vx = vx; this.vy = vy; this.vz = vz; this.id = id; this.n = n;
        }
    }
    ArrayList<Drop> drops = new ArrayList<>();
    // mobs
    static class Mob {
        int type, var, hurt, panic, timer, cd;
        double x, y, z, vx, vy, vz, dirx, diry, dirz, yaw, hp, maxHp, depth;
        double face, step;                                 // smoothed facing angle and walk cycle for the 3D model
        boolean tamed, sit, angry, onGround, inWater;
        Mob foe;                                          // untamed animal this one is fighting
        int foeT;                                         // ticks left on that grudge
        Mob(int type, int var, double x, double y, double z) {
            this.type = type; this.var = var; this.x = x; this.y = y; this.z = z; hp = maxHp = MHP[type];
        }
    }
    ArrayList<Mob> mobs = new ArrayList<>();
    Mob mount, targetMob, threat;                         // ridden mob, mob under the crosshair, mob that last attacked you
    double mAng, mOx, mOy, mOz, mTint, mScale = 1;         // state of the 3D mob model being drawn
    int mSky;                                              // sky colour at this frame's view direction
    int[][] gh;                                           // ground height of every column
    double tdist = 1e9;
    int pcd, threatT, noteT;
    String note = "";
    Random rnd = new Random();
    double[] zbuf = new double[RW * RH];                  // depth of each pixel, so dropped items hide behind blocks

    // crafting recipes: {output id, output count, input id, input qty, input id, input qty, ...}
    int[][] rec = {
        {9, 4, 8, 1},                         // Planks x4      <- Log
        {STICK, 4, 9, 2},                     // Sticks x4      <- Planks x2
        {13, 4, 25, 4},                       // Bricks x4      <- Cobblestone x4
        {12, 2, 25, 2, COAL, 1},              // Stone x2       <- Cobblestone x2 + Coal
        {10, 2, 3, 2, COAL, 1},               // Glass x2       <- Sand x2 + Coal
        {19, 2, GOLD, 1, COAL, 2},            // Glowrock x2    <- Gold Ingot + Coal x2
        {IPICK, 1, IRON, 3, STICK, 2},        // Iron Pickaxe
        {IAXE, 1, IRON, 3, STICK, 2},         // Iron Axe
        {ISHOVEL, 1, IRON, 1, STICK, 2},      // Iron Shovel
        {DPICK, 1, DIAMOND, 3, STICK, 2},     // Diamond Pickaxe
        {WSWORD, 1, 9, 2, STICK, 1},          // Wood Sword
        {SSWORD, 1, 25, 2, STICK, 1},         // Stone Sword
        {ISWORD, 1, IRON, 2, STICK, 1},       // Iron Sword
        {DSWORD, 1, DIAMOND, 2, STICK, 1},    // Diamond Sword
        {4, 1, SNOWB, 4},                     // Snow block <- 4 Snowballs
    };

    BufferedImage img = new BufferedImage(RW, RH, BufferedImage.TYPE_INT_RGB);
    int[] pix = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    int[][] tex = new int[NI * 3][256];                    // 16x16 texture per block: [id*3 + (0 side, 1 top, 2 bottom)]
    BufferedImage[] icon = new BufferedImage[NI];         // hotbar / menu icons
    int hx, hy, hz, qx, qy, qz, face;                     // result of cast()
    double ht, wt, wlen;                                   // ht = hit distance; wt/wlen = where water starts / how much water the ray crossed

    // add(name, color, hardness (ticks to break), best tool)  -> bigger hardness = slower
    void add(String nm, int c, int h, int t) { names[n] = nm; col[n] = c; hard[n] = h; tool[n] = t; drop[n] = n; n++; }
    void item(int id, String nm, int c) { names[id] = nm; col[id] = c; }
    void mkTool(int id, String nm, int c, int k, int p) { item(id, nm, c); kind[id] = k; pow[id] = p; }

    void makeBlocks() {
        add("Grass", 0x3CAA3C, 20, S);       // 1
        add("Dirt", 0x825A32, 20, S);        // 2
        add("Sand", 0xE6D796, 15, S);        // 3
        add("Snow", 0xF5F8FF, 10, S);        // 4
        add("Gravel", 0x8C8782, 25, S);      // 5
        add("Clay", 0xA0A5B9, 30, S);        // 6
        add("Leaves", 0x1E781E, 8, A);       // 7
        add("Log", 0x6E4B2D, 60, A);         // 8
        add("Planks", 0xBE965A, 45, A);      // 9
        add("Glass", 0xB4E6F0, 10, 0);       // 10
        add("Wool", 0xF0F0F0, 15, 0);        // 11
        add("Stone", 0x7D7D7D, 90, P);       // 12
        add("Bricks", 0x96502D, 110, P);     // 13
        add("Coal Ore", 0x282828, 130, P);   // 14
        add("Iron Ore", 0xD2AA96, 180, P);   // 15
        add("Gold Ore", 0xFAD232, 200, P);   // 16
        add("Diamond Ore", 0x50E6E6, 300, P);// 17
        add("Obsidian", 0x190A32, 600, P);   // 18
        add("Glowrock", 0xFFD264, 40, P);    // 19
        add("Bedrock", 0x141414, -1, 0);     // 20 (unbreakable)
        add("Red Wool", 0xB42828, 15, 0);    // 21
        add("Blue Wool", 0x3246B4, 15, 0);   // 22
        add("Green Wool", 0x50822A, 15, 0);  // 23
        add("Cactus", 0x28823C, 20, A);      // 24
        add("Cobblestone", 0x6E6E6E, 80, P); // 25
        add("Water", 0x2A5CC8, -1, 0);          // 26 (see-through, swimmable)
        add("Bone Block", 0xE8E0C8, 30, P);   // 27
        add("Lava", 0xF07020, -1, 0);         // 28 (unbreakable, and it sets you on fire)

        // what blocks drop when broken (default: the block itself)
        drop[1] = 2;          // Grass -> Dirt
        drop[10] = 0;         // Glass -> nothing
        drop[12] = 25;        // Stone -> Cobblestone
        drop[14] = COAL;      // Coal Ore -> Coal
        drop[15] = IRON;      // Iron Ore -> Iron Ingot
        drop[16] = GOLD;      // Gold Ore -> Gold Ingot
        drop[17] = DIAMOND;   // Diamond Ore -> Diamond
        drop[7] = 0;          // Leaves -> sticks / apples (see drops())
        drop[4] = SNOWB;      // Snow -> Snowballs (four of them make a snow block again)
        drop[WATER] = 0;
        drop[LAVA] = 0;
        // minimum tool power needed to get the drop (basic tools 4, iron 8, diamond 12)
        minPow[12] = minPow[13] = minPow[14] = minPow[25] = 4;
        minPow[15] = minPow[16] = 8;
        minPow[17] = minPow[18] = 12;

        mkTool(P, "Pickaxe", 0x5A5AC8, P, 4);
        mkTool(A, "Axe", 0xC85050, A, 4);
        mkTool(S, "Shovel", 0xDCB428, S, 4);
        item(F, "Apple", 0xDC2828);
        item(STICK, "Stick", 0x8C6432);
        item(COAL, "Coal", 0x303030);
        item(IRON, "Iron Ingot", 0xD8D8D8);
        item(GOLD, "Gold Ingot", 0xFFD700);
        item(DIAMOND, "Diamond", 0x50F0F0);
        mkTool(IPICK, "Iron Pickaxe", 0xD8D8D8, P, 8);
        mkTool(IAXE, "Iron Axe", 0xD8D8D8, A, 8);
        mkTool(ISHOVEL, "Iron Shovel", 0xD8D8D8, S, 8);
        mkTool(DPICK, "Diamond Pickaxe", 0x50F0F0, P, 12);
        item(WSWORD, "Wood Sword", 0xBE965A);
        item(SSWORD, "Stone Sword", 0x9A9A9A);
        item(ISWORD, "Iron Sword", 0xD8D8D8);
        item(DSWORD, "Diamond Sword", 0x50F0F0);
        item(PORK, "Raw Porkchop", 0xE89A9A);
        item(BEEF, "Raw Beef", 0xB04040);
        item(MUTTON, "Raw Mutton", 0xC06A5A);
        item(CHICK, "Raw Chicken", 0xF2C8A8);
        item(HMEAT, "Raw Horse Meat", 0x9A3A3A);
        item(LEATHER, "Leather", 0xA0703C);
        item(CARROT, "Carrot", 0xF08020);
        item(BONE, "Bone", 0xEDEDE0);
        item(SNOWB, "Snowball", 0xF4F8FF);
        item(COD, "Cod", FISHC[0]);
        item(SALMON, "Salmon", FISHC[1]);
        item(TUNA, "Tuna", FISHC[2]);
        item(CLOWN, "Clownfish", FISHC[3]);
        item(PUFFER, "Pufferfish", FISHC[4]);
        dmg[P] = 2; dmg[A] = 3; dmg[S] = 2; dmg[IPICK] = 3; dmg[IAXE] = 4; dmg[ISHOVEL] = 3; dmg[DPICK] = 4;
        dmg[WSWORD] = 4; dmg[SSWORD] = 5; dmg[ISWORD] = 6; dmg[DSWORD] = 8;
        food[F] = 6; food[CARROT] = 4; food[PORK] = 4; food[BEEF] = 4; food[MUTTON] = 3; food[CHICK] = 2; food[HMEAT] = 4;
        food[COD] = 3; food[SALMON] = 3; food[TUNA] = 4; food[CLOWN] = 2; food[PUFFER] = 1;
    }

    Mine() {
        makeBlocks();
        makeTextures();
        makeIcons();
        Random r = new Random();
        int[][] hm = new int[W][D];
        for (int x = 0; x < W; x++)
            for (int y = 0; y < D; y++) {
                int h = 16 + (int) (5 * Math.sin(x * 0.05) + 4 * Math.cos(y * 0.04) + 3 * Math.sin((x + y) * 0.09) + 2 * Math.sin(x * 0.3 + y * 0.2));
                hm[x][y] = h;
                for (int z = 0; z <= h; z++) {
                    int id;
                    if (z == 0) id = 20;
                    else if (z == h) id = h <= 12 ? 3 : h >= 24 ? 4 : 1;
                    else if (z >= h - 3) id = h <= 12 ? 3 : 2;
                    else if (r.nextInt(40) == 0) id = 14 + Math.min(r.nextInt(4), r.nextInt(4));
                    else if (r.nextInt(40) == 0) id = r.nextBoolean() ? 5 : 6;
                    else id = 12;
                    world[x][y][z] = id;
                }
                for (int z = h + 1; z <= SEA; z++) world[x][y][z] = WATER;   // lakes and seas
            }
        for (int x = 3; x < W - 3; x++)
            for (int y = 3; y < D - 3; y++) {
                int h = hm[x][y];
                if (world[x][y][h] != 1 || r.nextInt(60) != 0) continue;
                if (Math.abs(x - W / 2) < 4 && Math.abs(y - D / 2) < 4) continue;
                for (int z = h + 1; z <= h + 4; z++) world[x][y][z] = 8;
                for (int dx = -2; dx <= 2; dx++)
                    for (int dy = -2; dy <= 2; dy++)
                        for (int z = h + 3; z <= h + 5; z++)
                            if (!(Math.abs(dx) == 2 && Math.abs(dy) == 2) && world[x + dx][y + dy][z] == 0)
                                world[x + dx][y + dy][z] = 7;
            }
        // random bone structures: giant rib cages with a skull, and bone arches
        for (int k = 0; k < 40; k++) {
            int x = 15 + r.nextInt(W - 30), y = 15 + r.nextInt(D - 30), g0 = hm[x][y];
            if (g0 <= SEA + 1 || (Math.abs(x - W / 2) < 8 && Math.abs(y - D / 2) < 8)) continue;
            boolean ax2 = r.nextBoolean();
            if (k % 2 == 0) {
                int len = 9 + r.nextInt(5);
                for (int i = 0; i < len; i++) {
                    boneAt(ax2, x, y, g0, i, 0, 4);                              // spine
                    if (i % 2 == 1)
                        for (int sd = -1; sd <= 1; sd += 2) {                    // ribs
                            boneAt(ax2, x, y, g0, i, sd, 4); boneAt(ax2, x, y, g0, i, 2 * sd, 3);
                            boneAt(ax2, x, y, g0, i, 2 * sd, 2); boneAt(ax2, x, y, g0, i, 2 * sd, 1);
                            boneAt(ax2, x, y, g0, i, sd, 0);
                        }
                }
                for (int i = len; i < len + 3; i++)                              // skull with two eye holes
                    for (int j = -1; j <= 1; j++)
                        for (int z = 0; z <= 2; z++)
                            if (!(i == len + 2 && z == 1 && j != 0)) boneAt(ax2, x, y, g0, i, j, z);
                for (int i = 1; i <= 3; i++) boneAt(ax2, x, y, g0, -i, 0, 4 - i);   // tail
            } else {
                for (int z = 0; z <= 4; z++) {
                    boneAt(ax2, x, y, g0, 0, 0, z); boneAt(ax2, x, y, g0, 0, 1, z);
                    boneAt(ax2, x, y, g0, 7, 0, z); boneAt(ax2, x, y, g0, 7, 1, z);
                }
                for (int i = 1; i <= 6; i++) { boneAt(ax2, x, y, g0, i, 0, 5); if (i >= 2 && i <= 5) boneAt(ax2, x, y, g0, i, 0, 6); }
            }
        }
        // random lava pools: small sunken pockets of molten rock with an obsidian rim
        for (int k = 0; k < 10; k++) {
            int lx = 20 + r.nextInt(W - 40), ly = 20 + r.nextInt(D - 40), lh = hm[lx][ly];
            if (lh <= SEA + 2) continue;                              // never in the sea
            if (Math.hypot(lx - W / 2, ly - D / 2) < 20) continue;    // keep the spawn safe
            int rad = 2 + r.nextInt(3);
            for (int dx = -rad - 1; dx <= rad + 1; dx++)
                for (int dy = -rad - 1; dy <= rad + 1; dy++) {
                    int x = lx + dx, y = ly + dy;
                    if (x < 2 || y < 2 || x >= W - 2 || y >= D - 2) continue;
                    double d = Math.hypot(dx, dy);
                    if (d > rad + 0.6) continue;
                    for (int z = lh - 2; z <= lh; z++) world[x][y][z] = d > rad - 0.9 ? 18 : LAVA;
                    for (int z = lh + 1; z <= lh + 7 && z < H; z++) world[x][y][z] = 0;   // clear trees out of the pool
                }
        }
        gh = hm;
        int sx0 = W / 2, sy0 = D / 2;                          // spawn near the middle, but never in water
        for (int k = 0; k < 4000 && (hm[sx0][sy0] <= SEA + 1 || world[sx0][sy0][hm[sx0][sy0] + 1] != 0); k++) {
            sx0 = 8 + r.nextInt(W - 16); sy0 = 8 + r.nextInt(D - 16);
        }
        px = sx0 + 0.5; py = sy0 + 0.5; pz = hm[sx0][sy0] + 1.01;
        spx = px; spy = py; spz = pz; peak = pz;
        lightAll();
        for (int i = 0; i < 30; i++) { spawnLand(PIG); spawnLand(COW); spawnLand(SHEEP); spawnLand(CHICKEN); }
        for (int i = 0; i < 18; i++) spawnLand(HORSE);
        for (int i = 0; i < 6; i++) spawnWolfPack();              // wolves hunt in packs
        for (int i = 0; i < 26; i++) spawnLand(POLAR);            // polar bears: more of them, and a few near spawn
        for (int i = 0; i < 4; i++) spawnNear(POLAR, 10, 26);
        for (int i = 0; i < 12; i++) spawnLand(CAT);
        for (int i = 0; i < 10; i++) spawnLand(PANDA);
        for (int i = 0; i < 90; i++) spawnFish();

        // starting items
        give(P, 1); give(A, 1); give(S, 1);
        give(9, 16);        // Planks
        give(25, 16);       // Cobblestone
        give(8, 4);         // Logs
        give(F, 5);         // Apples
        give(STICK, 8);

        sel = 0;
        note = "WASD walk  -  mouse look  -  LMB mine / attack  -  RMB place / use  -  E inventory  -  G drop  -  1-9 hotbar";
        noteT = 480;

        setPreferredSize(new Dimension(960, 500));
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        setDoubleBuffered(true);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);
        try { robot = new Robot(); } catch (Throwable ex) { robot = null; }   // no mouse capture on a headless/restricted desktop
        new Timer(16, this).start();
    }

    // ---------- textures ----------
    static int hash(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }
    static double noise(int a, int b, int c) { return (hash(a, b, c) & 255) / 127.5 - 1; }   // -1..1
    static int shade(int c, double f) {
        int r = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * f));
        int g = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * f));
        int b = (int) Math.max(0, Math.min(255, (c & 255) * f));
        return (r << 16) | (g << 8) | b;
    }
    static int mixc(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    // colour of one texel. v: 0 = side, 1 = top, 2 = bottom. y = 0 is the top row of a side face.
    int texel(int id, int v, int x, int y) {
        int c = col[id];
        double nz = noise(id + v * 37, x, y), nz2 = noise(id + 99 + v * 37, x / 3, y / 3);   // fine noise, blotchy noise
        switch (id) {
            case 1:                                               // grass: green top, dirt sides with a green fringe
                if (v == 1) return shade(c, 1 + 0.12 * nz + 0.08 * nz2);
                if (v == 0 && y < 3 + (hash(x, 7, 7) & 1)) return shade(c, 1 + 0.12 * nz);
                return texel(2, 0, x, y);
            case 2:
                return (hash(x, y, 5) & 15) == 0 ? shade(c, 0.65) : shade(c, 1 + 0.12 * nz);
            case 3:
                return shade(c, 1 + 0.06 * nz);
            case 4:
                return mixc(shade(c, 1 + 0.03 * nz), 0xC8DCFF, 0.25 * (nz + 1) / 2);
            case 5:                                               // gravel: dark and light pebbles
                if ((hash(x, y, 3) & 7) == 0) return shade(c, 0.6);
                if ((hash(x, y, 4) & 7) == 0) return shade(c, 1.3);
                return shade(c, 1 + 0.25 * nz2);
            case 6:
                return shade(c, 1 + 0.05 * nz);
            case 7:                                               // leaves: dark holes
                if ((hash(x, y, 3) & 7) < 2) return shade(c, 0.45);
                return shade(c, 1 + 0.25 * nz + 0.15 * nz2);
            case 8:                                               // log: bark stripes / rings on the ends
                if (v != 0) {
                    int ring = (int) Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5));
                    if (ring >= 7) return shade(c, 0.9 + 0.1 * nz);
                    return shade(mixc(0xB48C55, 0x8A6638, ring % 2 == 0 ? 0.6 : 0), 1 + 0.05 * nz);
                }
                return shade(c, (x % 4 == 0 ? 0.7 : 1.0) + 0.1 * nz);
            case 9:                                               // planks: boards with seams
                if (y % 4 == 3) return shade(c, 0.62);
                if (x == ((y / 4) * 5 + 3) % 16) return shade(c, 0.78);
                return shade(c, 1 + 0.08 * nz + ((y / 4) % 2) * 0.05);
            case 10:                                              // glass: white frame and shine
                if (x == 0 || y == 0 || x == 15 || y == 15) return mixc(c, 0xFFFFFF, 0.75);
                if ((x + y) % 11 == 8) return mixc(c, 0xFFFFFF, 0.6);
                return shade(c, 1 + 0.04 * nz);
            case 11: case 21: case 22: case 23:                   // wool: woven checks
                return ((x + y) & 1) == 0 ? shade(c, 1.07 + 0.05 * nz) : shade(c, 0.9 + 0.05 * nz);
            case 12:
                return (hash(x, y, 6) & 15) == 0 ? shade(c, 0.7) : shade(c, 1 + 0.1 * nz + 0.12 * nz2);
            case 13:                                              // bricks with mortar
                if (y % 4 == 3 || (x + ((y / 4) & 1) * 4) % 8 == 0) return shade(0xB0B0B0, 1 + 0.05 * nz);
                return shade(c, 1 + 0.14 * nz);
            case 14: case 15: case 16: case 17:                   // ores: stone with coloured blobs
                for (int k = 0; k < 6; k++) {
                    int bx = Math.floorMod(hash(k, id, 1), 13) + 1, by = Math.floorMod(hash(k, id, 2), 13) + 1;
                    if ((x == bx || x == bx + 1) && (y == by || y == by + 1)) return shade(c, 1 + 0.15 * nz);
                }
                return texel(12, v, x, y);
            case 18:                                              // obsidian: violet streaks
                if ((x * 3 + y * 5 + (hash(id, x / 4, y / 4) & 7)) % 11 == 0) return mixc(c, 0x7040B0, 0.7);
                return shade(c, 1 + 0.3 * nz2);
            case 19:                                              // glowrock: bright blotches
                return shade(mixc(0xFFB030, 0xFFF0A0, (nz2 + 1) / 2), 1 + 0.08 * nz);
            case 20:                                              // bedrock: dark rough
                return shade(0x808080, 0.3 + 0.45 * (nz2 + 1) + 0.15 * nz);
            case 24:                                              // cactus: ribs and spines
                if (x % 4 == 1) return shade(c, 0.7);
                if ((hash(x, y, 8) & 31) == 0) return 0xE8E8B0;
                return shade(c, 0.95 + 0.15 * nz);
            case 25: {                                            // cobblestone: blobby grey stones
                int cell = hash(x / 4, y / 4, 11) & 3;
                int k = hash(x, y, 12) & 15;
                if (x % 4 == 0 || y % 4 == 0) return shade(c, 0.55);
                return shade(c, 0.9 + cell * 0.08 + (k == 0 ? -0.2 : 0.06 * nz));
            }
            case 26:                                              // water: gentle waves
                return mixc(shade(c, 1 + 0.08 * Math.sin(x * 0.8 + y * 1.7)), 0x8FC8FF, 0.12 + 0.1 * nz);
            case 27:                                              // bone: pale with cracks
                if ((hash(x / 2, y / 2, 9) & 15) == 0) return shade(c, 0.7);
                return shade(c, 1 + 0.06 * nz);
            case 28: {                                            // lava: dark crust with glowing cracks
                int k = hash(x / 2, y / 2, 21) & 15;
                if (k < 3) return shade(0x541A08, 1 + 0.15 * nz);
                if ((x * 3 + y * 5) % 13 == 0) return mixc(0xFFC830, 0xFFF4B0, (nz2 + 1) / 2);
                return shade(0xE05818, 0.82 + 0.22 * (nz2 + 1) / 2 + 0.1 * nz);
            }
            default:
                return shade(c, 1 + 0.1 * nz);
        }
    }

    void makeTextures() {
        for (int id = 1; id <= NB; id++)
            for (int v = 0; v < 3; v++)
                for (int y = 0; y < 16; y++)
                    for (int x = 0; x < 16; x++)
                        tex[id * 3 + v][y * 16 + x] = texel(id, v, x, y);
    }

    // ---------- icons ----------
    void ipx(int[] p, int x, int y, int c) { if (x >= 0 && y >= 0 && x < 16 && y < 16) p[y * 16 + x] = c; }

    void irect(int[] p, int x0, int y0, int x1, int y1, int c) {
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) ipx(p, x, y, c);
    }

    static int bright(int c, double f) { return 0xFF000000 | shade(c & 0xFFFFFF, f); }

    void makeIcons() {
        for (int id = 1; id < NI; id++) {
            if (names[id] == null) continue;
            BufferedImage im = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            int[] p = ((DataBufferInt) im.getRaster().getDataBuffer()).getData();
            int c = 0xFF000000 | col[id];
            if (id <= NB) {                                    // blocks show their top texture
                int[] t = tex[id * 3 + 1];
                for (int i = 0; i < 256; i++) p[i] = 0xFF000000 | t[i];
                for (int i = 0; i < 16; i++) {
                    p[15 * 16 + i] = bright(p[15 * 16 + i], 0.8);
                    p[i * 16 + 15] = bright(p[i * 16 + 15], 0.8);
                }
            } else if (kind[id] != 0) {                        // pickaxe / axe / shovel: handle + head
                for (int i = 0; i < 11; i++) ipx(p, 3 + i, 14 - i, 0xFF6E4B2D);
                for (int x = 8; x <= 14; x++)
                    for (int y = 1; y <= 6; y++)
                        if ((x - 8) + (y - 1) <= 6) ipx(p, x, y, c);
                for (int x = 9; x <= 13; x++) ipx(p, x, 2, bright(c, 1.25));
            } else if (dmg[id] > 0) {                          // swords: blade, guard, grip
                for (int i = 0; i < 10; i++) { ipx(p, 4 + i, 12 - i, c); ipx(p, 5 + i, 12 - i, bright(c, 1.2)); }
                ipx(p, 2, 13, 0xFFE8D060); ipx(p, 3, 12, 0xFFE8D060); ipx(p, 4, 11, 0xFFE8D060);
                ipx(p, 2, 11, 0xFF6E4B2D); ipx(p, 3, 11, 0xFF6E4B2D); ipx(p, 2, 12, 0xFF6E4B2D);
            } else if (food[id] > 0) {                         // food: round with a highlight
                for (int x = 3; x <= 12; x++)
                    for (int y = 4; y <= 13; y++)
                        if ((x - 7.5) * (x - 7.5) + (y - 8.5) * (y - 8.5) < 20) ipx(p, x, y, c);
                ipx(p, 6, 6, bright(c, 1.5)); ipx(p, 7, 6, bright(c, 1.35)); ipx(p, 6, 7, bright(c, 1.35));
            } else {                                           // ingots, gems, sticks: a small faceted lump
                for (int x = 4; x <= 11; x++)
                    for (int y = 5; y <= 11; y++)
                        if ((x - 4) + (11 - x) + Math.abs(y - 8) * 2 < 16) ipx(p, x, y, c);
                ipx(p, 5, 6, bright(c, 1.5)); ipx(p, 6, 6, bright(c, 1.3));
                ipx(p, 10, 10, bright(c, 0.7));
            }
            icon[id] = im;
        }
    }

    // ---------- world helpers ----------
    void boneAt(boolean alongX, int x, int y, int g0, int i, int j, int z) {
        int bx = x + (alongX ? i : j), by = y + (alongX ? j : i), bz = g0 + 1 + z;
        if (bx < 1 || by < 1 || bx >= W - 1 || by >= D - 1 || bz < 1 || bz >= H) return;
        if (world[bx][by][bz] == 0) world[bx][by][bz] = BONEB;
    }

    void lightAll() {
        for (int x = 0; x < W; x++)
            for (int y = 0; y < D; y++) {
                int t = H - 1;
                while (t >= 0 && world[x][y][t] == 0) t--;
                top[x][y] = t;
                for (int z = 0; z < H; z++) lm[x][y][z] = 0;
            }
        ArrayDeque<int[]> q = new ArrayDeque<>();
        for (int x = 0; x < W; x++)
            for (int y = 0; y < D; y++)
                for (int z = 0; z < H; z++)
                    if (world[x][y][z] == 19 || (world[x][y][z] == LAVA && (z + 1 >= H || world[x][y][z + 1] != LAVA))) {
                        lm[x][y][z] = 15; q.add(new int[]{x, y, z});                    // only the top of a pool glows
                    }
        int[] dxs = {1, -1, 0, 0, 0, 0}, dys = {0, 0, 1, -1, 0, 0}, dzs = {0, 0, 0, 0, 1, -1};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            int l = lm[c[0]][c[1]][c[2]];
            if (l <= 1) continue;
            for (int k = 0; k < 6; k++) {
                int nx = c[0] + dxs[k], ny = c[1] + dys[k], nz = c[2] + dzs[k];
                if (nx < 0 || ny < 0 || nz < 0 || nx >= W || ny >= D || nz >= H) continue;
                int id = world[nx][ny][nz];
                if (id != 0 && id != 10 && id != 26) continue;       // light passes air, glass, water
                if (lm[nx][ny][nz] >= l - 1) continue;
                lm[nx][ny][nz] = l - 1;
                q.add(new int[]{nx, ny, nz});
            }
        }
    }

    // put one animal on top of the ground at column (x, y); false if that column is no good
    boolean spawnMobAt(int type, int x, int y) {
        if (x < 2 || y < 2 || x >= W - 2 || y >= D - 2 || gh[x][y] <= SEA + 1) return false;
        int z = gh[x][y] + 1;
        while (z < H && world[x][y][z] != 0) z++;
        if (z >= H || z <= SEA) return false;
        mobs.add(new Mob(type, rnd.nextInt(5), x + 0.5, y + 0.5, z));
        return true;
    }

    void spawnLand(int type) {
        boolean cold = type == POLAR;                    // polar bears look for snow first
        for (int k = 0; k < 400; k++) {
            int x = 4 + rnd.nextInt(W - 8), y = 4 + rnd.nextInt(D - 8);
            if (Math.abs(x + 0.5 - px) < 7 && Math.abs(y + 0.5 - py) < 7) continue;
            if (cold && k < 300 && world[x][y][gh[x][y]] != 4) continue;
            if (spawnMobAt(type, x, y)) return;
        }
    }

    // put an animal in a ring around the player, so it is easy to actually meet one
    void spawnNear(int type, int min, int max) {
        for (int k = 0; k < 600; k++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double d = min + rnd.nextInt(Math.max(1, max - min));
            int x = (int) (px + Math.cos(a) * d), y = (int) (py + Math.sin(a) * d);
            if (x < 3 || y < 3 || x >= W - 3 || y >= D - 3) continue;
            if (spawnMobAt(type, x, y)) return;
        }
    }

    // wolves spawn as a pack: three to five of them on one patch of open land
    void spawnWolfPack() {
        for (int k = 0; k < 300; k++) {
            int x = 8 + rnd.nextInt(W - 16), y = 8 + rnd.nextInt(D - 16);
            if (Math.abs(x + 0.5 - px) < 9 && Math.abs(y + 0.5 - py) < 9) continue;
            boolean land = true;                             // a pack needs dry land around the anchor
            for (int dx = -1; dx <= 1 && land; dx++)
                for (int dy = -1; dy <= 1 && land; dy++)
                    if (gh[x + dx][y + dy] <= SEA + 1) land = false;
            if (!land || !spawnMobAt(WOLF, x, y)) continue;  // anchor wolf first: a pack is never empty
            int n = 2 + rnd.nextInt(3);                      // two to four more around it
            for (int i = 0; i < n; i++)
                spawnMobAt(WOLF, x + rnd.nextInt(7) - 3, y + rnd.nextInt(7) - 3);
            return;
        }
    }

    void spawnFish() {
        for (int k = 0; k < 200; k++) {
            int x = rnd.nextInt(W), y = rnd.nextInt(D);
            for (int z = SEA; z >= 1; z--)
                if (world[x][y][z] == WATER) {
                    mobs.add(new Mob(FISH, rnd.nextInt(5), x + 0.5, y + 0.5, z + 0.15));
                    return;
                }
        }
    }

    void give(int id, int cnt) {
        if (id <= 0 || id >= NI || cnt <= 0) return;
        inv[id] += cnt;
        for (int i = 0; i < 9; i++) if (slot[i] == id) return;
        for (int i = 0; i < 9; i++) if (slot[i] == 0) { slot[i] = id; return; }
    }

    // ---------- collision ----------
    boolean solidAt(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= W || y >= D) return true;
        if (z >= H) return false;
        int id = world[x][y][z];
        return id != 0 && id != WATER && id != LAVA;
    }

    boolean waterAt(double x, double y, double z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        if (ix < 0 || iy < 0 || iz < 0 || ix >= W || iy >= D || iz >= H) return false;
        return world[ix][iy][iz] == WATER;
    }

    boolean lavaAt(double x, double y, double z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        if (ix < 0 || iy < 0 || iz < 0 || ix >= W || iy >= D || iz >= H) return false;
        return world[ix][iy][iz] == LAVA;
    }

    boolean blocked(double x, double y, double z) {
        double r = 0.3;
        int x0 = (int) Math.floor(x - r), x1 = (int) Math.floor(x + r);
        int y0 = (int) Math.floor(y - r), y1 = (int) Math.floor(y + r);
        int z0 = (int) Math.floor(z + 0.001), z1 = (int) Math.floor(z + 1.79);
        for (int ix = x0; ix <= x1; ix++)
            for (int iy = y0; iy <= y1; iy++)
                for (int iz = z0; iz <= z1; iz++)
                    if (solidAt(ix, iy, iz)) return true;
        return false;
    }

    boolean blockedMob(double x, double y, double z, double r) {
        int x0 = (int) Math.floor(x - r), x1 = (int) Math.floor(x + r);
        int y0 = (int) Math.floor(y - r), y1 = (int) Math.floor(y + r);
        int z0 = (int) Math.floor(z + 0.001), z1 = (int) Math.floor(z + 0.85);
        for (int ix = x0; ix <= x1; ix++)
            for (int iy = y0; iy <= y1; iy++)
                for (int iz = z0; iz <= z1; iz++)
                    if (solidAt(ix, iy, iz)) return true;
        return false;
    }

    // move the player, one axis at a time so sliding along walls works
    void move(double dx, double dy, double dz) {
        int steps = (int) Math.max(1, Math.ceil(Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) / 0.15));
        for (int i = 0; i < steps; i++) {
            if (!blocked(px + dx / steps, py, pz)) px += dx / steps;
            if (!blocked(px, py + dy / steps, pz)) py += dy / steps;
        }
        int vstep = (int) Math.max(1, Math.ceil(Math.abs(dz) / 0.05));
        for (int i = 0; i < vstep; i++) {
            double s = dz / vstep;
            if (!blocked(px, py, pz + s)) pz += s;
            else { if (s < 0) onGround = true; vz = 0; break; }
        }
    }

    // ---------- ray casting (block the crosshair points at) ----------
    void cast() {
        hx = hy = hz = -1; face = -1; qx = qy = qz = 0; ht = FAR; wt = 0; wlen = 0;
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        double dx = Math.cos(yaw) * cp, dy = Math.sin(yaw) * cp, dz = sp;
        double ox = px, oy = py, oz = pz + 1.62;
        int ix = (int) Math.floor(ox), iy = (int) Math.floor(oy), iz = (int) Math.floor(oz);
        if (iz >= 0 && iz < H && ix >= 0 && iy >= 0 && ix < W && iy < D) {
            int id0 = world[ix][iy][iz];
            if (id0 != 0 && id0 != WATER) { hx = ix; hy = iy; hz = iz; ht = 0; face = 2; return; }
        }
        int stepX = dx >= 0 ? 1 : -1, stepY = dy >= 0 ? 1 : -1, stepZ = dz >= 0 ? 1 : -1;
        double tdx = dx != 0 ? Math.abs(1 / dx) : Double.MAX_VALUE;
        double tdy = dy != 0 ? Math.abs(1 / dy) : Double.MAX_VALUE;
        double tdz = dz != 0 ? Math.abs(1 / dz) : Double.MAX_VALUE;
        double tmx = dx > 0 ? ((ix + 1) - ox) / dx : dx < 0 ? (ix - ox) / dx : Double.MAX_VALUE;
        double tmy = dy > 0 ? ((iy + 1) - oy) / dy : dy < 0 ? (iy - oy) / dy : Double.MAX_VALUE;
        double tmz = dz > 0 ? ((iz + 1) - oz) / dz : dz < 0 ? (iz - oz) / dz : Double.MAX_VALUE;
        boolean sawWater = false;
        while (true) {
            int axis;
            double t;
            if (tmx <= tmy && tmx <= tmz) { t = tmx; tmx += tdx; ix += stepX; axis = 0; }
            else if (tmy <= tmz) { t = tmy; tmy += tdy; iy += stepY; axis = 1; }
            else { t = tmz; tmz += tdz; iz += stepZ; axis = 2; }
            if (t > REACH) break;
            if (ix < 0 || iy < 0 || iz < 0 || ix >= W || iy >= D || iz >= H) break;
            int id = world[ix][iy][iz];
            if (id == 0) continue;
            if (id == WATER) { if (!sawWater) { wt = t; sawWater = true; } wlen = t - wt; continue; }
            hx = ix; hy = iy; hz = iz; ht = t; face = axis;
            if (axis == 0) qx = -stepX; else if (axis == 1) qy = -stepY; else qz = -stepZ;
            break;
        }
    }

    // ---------- breaking, placing, using ----------
    void updateMining() {
        int id = -1, hand = slot[sel];
        if (hx >= 0 && ht <= REACH) id = world[hx][hy][hz];
        if (id <= 0 || id == WATER || hard[id] < 0 || (targetMob != null && tdist < ht)) { progress = 0; tx = -1; return; }
        if (hx != tx || hy != ty || hz != tz) progress = 0;
        tx = hx; ty = hy; tz = hz;
        int p = 1;
        if (kind[hand] != 0 && kind[hand] == tool[id]) {
            p = pow[hand];
            if (minPow[id] > 0 && pow[hand] < minPow[id]) p = 1;   // tool too weak: slow, and no drop
        }
        progress += Math.max(1, p);
        if (progress >= hard[id]) { breakBlock(hx, hy, hz, hand); progress = 0; }
    }

    void breakBlock(int x, int y, int z, int hand) {
        int id = world[x][y][z];
        world[x][y][z] = 0;
        if (id == 7) {                                            // leaves: sticks, sometimes an apple
            if (rnd.nextDouble() < 0.35) spawnDrop(x, y, z, STICK, 1);
            else if (rnd.nextDouble() < 0.08) spawnDrop(x, y, z, F, 1);
        } else if (drop[id] != 0) {
            boolean ok = minPow[id] <= 0 || (kind[hand] == tool[id] && pow[hand] >= minPow[id]);
            if (ok) spawnDrop(x, y, z, drop[id], 1);
        }
        lightAll();
    }

    void spawnDrop(double x, double y, double z, int id, int cnt) {
        drops.add(new Drop(x + 0.5, y + 0.5, z + 0.4,
                (rnd.nextDouble() - 0.5) * 2, (rnd.nextDouble() - 0.5) * 2, 2 + rnd.nextDouble() * 2, id, cnt));
    }

    void placeBlock() {
        int hand = slot[sel];
        if (hand <= 0 || hand > NB || inv[hand] <= 0) return;
        if (hx < 0 || ht > REACH || face < 0) return;
        int nx = hx + qx, ny = hy + qy, nz = hz + qz;
        if (nx < 1 || ny < 1 || nz < 0 || nx >= W - 1 || ny >= D - 1 || nz >= H) return;
        int there = world[nx][ny][nz];
        if (there != 0 && there != WATER) return;
        // never place a block inside the player
        if (nx + 1 > px - 0.3 && nx < px + 0.3 && ny + 1 > py - 0.3 && ny < py + 0.3
                && nz + 1 > pz + 0.05 && nz < pz + 1.75) return;
        world[nx][ny][nz] = hand;
        inv[hand]--;
        if (inv[hand] <= 0) slot[sel] = 0;
        lightAll();
    }

    void eat(int id) {
        if (id <= 0 || inv[id] <= 0) return;
        inv[id]--;
        hunger = Math.min(20, hunger + food[id]);
        hp = Math.min(20, hp + food[id] * 0.4);
        note = "Ate " + names[id];
        noteT = 90;
        if (inv[id] <= 0) {
            for (int i = 0; i < 9; i++) if (slot[i] == id) slot[i] = 0;
        }
    }

    void use() {
        if (mount != null) { mount = null; note = "Dismounted"; noteT = 90; return; }
        if (targetMob != null) { interactMob(targetMob); return; }
        int hand = slot[sel];
        cast();
        if (hx >= 0 && ht <= REACH && hand > 0 && hand <= NB) { placeBlock(); return; }
        if (hand > 0 && food[hand] > 0 && hunger < 20) eat(hand);
    }

    void attack(Mob m) {
        int hand = slot[sel];
        m.hp -= Math.max(1, dmg[hand]);
        m.hurt = 60;                           // glows red for about a second
        sound(m.type, Math.hypot(m.x - px, m.y - py));
        m.panic = 90;                          // only wild animals act on this; see updateMobs
        // wolves, cats, pandas and polar bears fight back - farm animals just run. A tamed animal never turns on you.
        if (!m.tamed && fightsBack(m.type)) m.angry = true;
        double dx = m.x - px, dy = m.y - py, l = Math.hypot(dx, dy);
        if (l < 0.001) l = 1;
        m.vx += dx / l * 3.5;
        m.vy += dy / l * 3.5;
        m.vz = 3.2;
        if (mount == m) mount = null;
        if (m.hp <= 0) killMob(m);
    }

    void killMob(Mob m) {
        switch (m.type) {
            case PIG:     spawnDrop(m.x, m.y, m.z, PORK, 1 + rnd.nextInt(2)); break;
            case COW:     spawnDrop(m.x, m.y, m.z, BEEF, 1 + rnd.nextInt(2)); spawnDrop(m.x, m.y, m.z, LEATHER, 1); break;
            case SHEEP:   spawnDrop(m.x, m.y, m.z, MUTTON, 1 + rnd.nextInt(2)); spawnDrop(m.x, m.y, m.z, 11, 1); break;
            case CHICKEN: spawnDrop(m.x, m.y, m.z, CHICK, 1); break;
            case HORSE:   spawnDrop(m.x, m.y, m.z, HMEAT, 1 + rnd.nextInt(2)); spawnDrop(m.x, m.y, m.z, LEATHER, 1); break;
            case WOLF:    spawnDrop(m.x, m.y, m.z, BONE, 1); break;
            case POLAR:   spawnDrop(m.x, m.y, m.z, HMEAT, 2); spawnDrop(m.x, m.y, m.z, LEATHER, 1); break;
            case CAT:     spawnDrop(m.x, m.y, m.z, BONE, 1); break;
            case PANDA:   spawnDrop(m.x, m.y, m.z, BONE, 1); break;
            case FISH:    spawnDrop(m.x, m.y, m.z, COD + Math.floorMod(m.var, 5), 1); break;
            default: break;
        }
        mobs.remove(m);
        if (targetMob == m) targetMob = null;
        if (threat == m) threat = null;
        if (mount == m) mount = null;
        for (Mob o : mobs) if (o.foe == m) { o.foe = null; o.foeT = 0; }
    }

    void interactMob(Mob m) {
        int hand = slot[sel];
        boolean held = hand > 0 && inv[hand] > 0;
        if (!m.tamed) {
            if (m.type == WOLF && held && (hand == BONE || hand == BONEB)) { tame(m, hand, "wolf"); return; }
            if (m.type == CAT && held && isFish(hand)) { tame(m, hand, "cat"); return; }
            if (m.type == POLAR && held && hand == SNOWB) { tame(m, hand, "polar bear"); return; }
            if (m.type == WOLF) { note = "Wolves tame with a bone or a bone block"; noteT = 160; return; }
            if (m.type == CAT) { note = "Cats tame with any raw fish"; noteT = 160; return; }
            if (m.type == POLAR) { note = "Polar bears tame with snowballs"; noteT = 160; return; }
            if (m.type == HORSE) {
                if (held && hand == CARROT) { tame(m, hand, "horse"); note = "Horse tamed - right-click to ride"; }
                else { note = "Horses have to be tamed with a carrot"; }
                noteT = 140;
                return;
            }
            if (m.type == PIG) { m.tamed = true; m.sit = false; mount = m; note = "Riding a pig"; noteT = 90; return; }
            if (food[hand] > 0 && hunger < 20) eat(hand);
            return;
        }
        // tamed: rideable animals are mounted with a right click, everything sits with a shift right click
        if (rideable(m.type) && !shiftDown) {
            m.sit = false;
            mount = m;
            note = "Riding a " + speciesName(m.type) + " - right-click to get off";
            noteT = 110;
            return;
        }
        m.sit = !m.sit;
        note = speciesName(m.type) + (m.sit ? " sits down" : " follows you");
        noteT = 90;
    }

    void tame(Mob m, int itemId, String what) {
        inv[itemId]--;
        if (inv[itemId] <= 0) for (int i = 0; i < 9; i++) if (slot[i] == itemId) slot[i] = 0;
        m.tamed = true;
        m.angry = false;
        m.panic = 0;
        m.foe = null;
        m.foeT = 0;
        m.sit = false;
        sound(m.type, 2);
        note = "You tamed a " + what + " - shift right-click to make it sit";
        noteT = 160;
    }

    boolean isFish(int id) { return id >= COD && id <= PUFFER; }
    boolean fightsBack(int t) { return t == WOLF || t == CAT || t == PANDA || t == POLAR; }
    // old rivalries: a dog or wolf chases every sheep, a cat chases every pig and chicken
    boolean rival(int hunter, int prey) {
        return (hunter == WOLF && prey == SHEEP) || (hunter == CAT && (prey == PIG || prey == CHICKEN));
    }

    Mob findPrey(Mob m) {
        if (m.type != WOLF && m.type != CAT) return null;
        Mob best = null;
        double bd = 18 * 18;
        for (Mob o : mobs) {
            if (o == m || o.hp <= 0 || !rival(m.type, o.type)) continue;
            if (m.tamed && o.tamed) continue;                      // never hunt the owner's other pets
            double d = (o.x - m.x) * (o.x - m.x) + (o.y - m.y) * (o.y - m.y);
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }
    boolean rideable(int t) { return t == HORSE || t == PIG || t == POLAR; }

    double mobDamage(Mob m) {
        switch (m.type) {
            case POLAR: return 6;               // the hardest hitting animal
            case WOLF:  return 3;
            case PANDA: return 3;
            case CAT:   return 2;
            case HORSE: return 2;
            default:    return 1;
        }
    }

    double mountSpeed(int t) {
        if (t == HORSE) return 10.5;           // much faster than a pig
        if (t == POLAR) return 7.0;
        if (t == PIG) return 5.0;
        return 6.5;
    }

    void mobAttack(Mob a, Mob b) {
        b.hp -= mobDamage(a);
        b.hurt = 60;
        sound(b.type, Math.hypot(b.x - px, b.y - py));
        b.panic = 70;
        if (!b.tamed && fightsBack(b.type)) b.angry = true;
        if (b.tamed && fightsBack(b.type) && a != null && !a.tamed) { b.foe = a; b.foeT = 900; }   // the fighters hit back
        double dx = b.x - a.x, dy = b.y - a.y, l = Math.hypot(dx, dy);
        if (l < 0.001) l = 1;
        b.vx += dx / l * 3;
        b.vy += dy / l * 3;
        b.vz = 2.5;
    }

    void damage(double d) { damage(d, null); }

    void damage(double d, Mob from) {
        hp -= d;
        flash = 12;
        sound(-1, 0);
        if (from != null && from.hp > 0) { threat = from; threatT = 600; }
        if (hp <= 0) {
            hp = 20; hunger = 20; air = 300; drownT = 0; burn = 0; fireT = 0;
            px = spx; py = spy; pz = spz; vz = 0; mvx = 0; mvy = 0; peak = pz;
            mount = null; threat = null; threatT = 0;
            note = "You died and woke up at the spawn point";
            noteT = 200;
        }
    }

    // ---------- simulation ----------
    void physics(double dt) {
        boolean inL = lavaAt(px, py, pz + 0.3) || lavaAt(px, py, pz + 1.2);
        boolean inW = !inL && (waterAt(px, py, pz + 0.3) || waterAt(px, py, pz + 1.2));
        // you keep swimming for a moment above the surface, which is what lets you pull yourself over the bank
        boolean swimL = inL || lavaAt(px, py, pz - 1.15);
        boolean swimW = !swimL && (inW || waterAt(px, py, pz - 1.15));
        double ax = 0, ay = 0;
        if (fwd) { ax += Math.cos(yaw); ay += Math.sin(yaw); }
        if (back) { ax -= Math.cos(yaw); ay -= Math.sin(yaw); }
        if (right) { ax += Math.sin(yaw); ay -= Math.cos(yaw); }
        if (left) { ax -= Math.sin(yaw); ay += Math.cos(yaw); }
        if (turnL) yaw += 2.2 * dt;
        if (turnR) yaw -= 2.2 * dt;
        if (lookU) pitch = Math.min(1.55, pitch + 1.8 * dt);
        if (lookD) pitch = Math.max(-1.55, pitch - 1.8 * dt);
        double len = Math.hypot(ax, ay);
        if (len > 0.0001) { ax /= len; ay /= len; }
        double speed = inL ? 2.0 : inW ? 3.1 : 5.2;         // faster walk, and it eases in instead of snapping
        double acc = onGround ? 16 : 10;
        mvx += (ax * speed - mvx) * Math.min(1, acc * dt);
        mvy += (ay * speed - mvy) * Math.min(1, acc * dt);
        if (jump && onGround && !inW && !inL) { vz = 8.2; onGround = false; }
        if (swimL) {                                        // lava holds you up a little and you can swim up out of it
            vz -= 9 * dt;
            vz = Math.max(vz, -2.1);
            if (jump) vz = Math.min(4.6, vz + 30 * dt);
        } else if (swimW) {
            vz -= 7 * dt;
            vz = Math.max(vz, -3.5);
            if (jump) vz = Math.min(5.8, vz + 34 * dt);
        } else {
            vz -= 26 * dt;
            if (vz < -55) vz = -55;
        }
        boolean wasGround = onGround;
        onGround = false;
        move(mvx * dt, mvy * dt, vz * dt);
        if (swimW || swimL) {
            // swimming out: walk against a bank and you haul yourself up onto it instead of bobbing there forever
            double l2 = Math.hypot(mvx, mvy);
            if (l2 > 0.2) {
                double fx2 = px + mvx / l2 * 0.45, fy2 = py + mvy / l2 * 0.45;
                if (blocked(fx2, fy2, pz) && !blocked(fx2, fy2, pz + 1.02)) {
                    pz += Math.min(0.2, 2.0 * dt + 0.08);
                    if (vz < 0) vz = 0;
                    onGround = true;
                }
            }
        }
        if (!onGround && blocked(px, py, pz - 0.05)) onGround = true;
        if (onGround) {
            if (!wasGround && peak - pz > 3.5) damage((peak - pz - 3) * 2.2);
            peak = pz;
        } else if (pz > peak) peak = pz;
        if (pz < -4) damage(5);
        underwater = waterAt(px, py, pz + 1.55);
    }

    void ride(double dt) {
        Mob m = mount;
        if (m == null || m.hp <= 0 || !mobs.contains(m)) { mount = null; return; }
        double f = 0, s = 0;
        if (fwd) f += 1;
        if (back) f -= 1;
        if (right) s += 1;
        if (left) s -= 1;
        m.dirx = Math.cos(yaw) * f + Math.sin(yaw) * s;
        m.diry = Math.sin(yaw) * f - Math.cos(yaw) * s;
        double l = Math.hypot(m.dirx, m.diry);
        if (l > 0.0001) { m.dirx /= l; m.diry /= l; }
        m.yaw = yaw;
        mobPhysics(m, dt, mountSpeed(m.type));
        double seat = m.type == HORSE ? 1.5 : m.type == POLAR ? 1.1 : 0.95;
        px = m.x; py = m.y; pz = m.z + seat;
        mvx = 0; mvy = 0;
        peak = pz;
        onGround = m.onGround;
        underwater = waterAt(px, py, pz + 1.55);
    }

    void mobPhysics(Mob m, double dt, double speed) {
        double stepX = (m.dirx * speed + m.vx) * dt;
        double stepY = (m.diry * speed + m.vy) * dt;
        m.vx *= 0.86;
        m.vy *= 0.86;
        if (!blockedMob(m.x + stepX, m.y, m.z, 0.28)) m.x += stepX;
        else if (m.onGround && !blockedMob(m.x + stepX, m.y, m.z + 0.9, 0.28)) m.vz = 7.2;   // hop up a step
        if (!blockedMob(m.x, m.y + stepY, m.z, 0.28)) m.y += stepY;
        else if (m.onGround && !blockedMob(m.x, m.y + stepY, m.z + 0.9, 0.28)) m.vz = 7.2;
        m.vz -= 26 * dt;
        if (m.inWater) m.vz = Math.max(m.vz, -0.8);
        double stepZ = m.vz * dt;
        if (!blockedMob(m.x, m.y, m.z + stepZ, 0.28)) { m.z += stepZ; m.onGround = false; }
        else { if (stepZ < 0) m.onGround = true; m.vz = 0; }
        if (!m.onGround && blockedMob(m.x, m.y, m.z - 0.02, 0.28)) m.onGround = true;
        if (m.type != FISH && m.inWater && m.vz < 0) m.vz = 0;
    }

    void fishAI(Mob m, double dt) {
        if (--m.timer <= 0) {
            m.timer = 60 + rnd.nextInt(120);
            double a = rnd.nextDouble() * Math.PI * 2;
            m.dirx = Math.cos(a);
            m.diry = Math.sin(a);
            m.dirz = (rnd.nextDouble() - 0.5) * 0.8;
        }
        if (Math.hypot(m.x - px, m.y - py) < 1.2) {                 // scatter from the player
            m.dirx = m.x - px; m.diry = m.y - py;
            double l = Math.hypot(m.dirx, m.diry);
            if (l > 0.001) { m.dirx /= l; m.diry /= l; }
        }
        double nx = m.x + m.dirx * 1.1 * dt, ny = m.y + m.diry * 1.1 * dt;
        int bx = (int) Math.floor(nx), by = (int) Math.floor(ny), bz = (int) Math.floor(m.z);
        if (bx >= 0 && by >= 0 && bz >= 0 && bx < W && by < D && bz < H && world[bx][by][bz] == WATER) {
            m.x = nx; m.y = ny;
        } else {
            m.dirx = -m.dirx; m.diry = -m.diry;
        }
        double nz = m.z + m.dirz * 0.6 * dt;
        if (waterAt(m.x, m.y, nz) && waterAt(m.x, m.y, nz + 0.3)) m.z = nz;
        else m.dirz = -m.dirz;
        m.yaw = Math.atan2(m.diry, m.dirx);
        faceToward(m, m.yaw, dt);
        m.step += dt * 5;
        m.inWater = true;
    }

    String speciesName(int t) {
        switch (t) {
            case PIG: return "pig"; case COW: return "cow"; case SHEEP: return "sheep";
            case CHICKEN: return "chicken"; case HORSE: return "horse"; case WOLF: return "wolf";
            case POLAR: return "polar bear"; case CAT: return "cat"; case PANDA: return "panda";
            case FISH: return "fish"; default: return "mob";
        }
    }

    void updateMobs(double dt) {
        for (int i = mobs.size() - 1; i >= 0; i--) {
            Mob m = mobs.get(i);
            if (m.hurt > 0) m.hurt--;
            if (m.panic > 0) m.panic--;
            if (m.cd > 0) m.cd--;
            m.inWater = waterAt(m.x, m.y, m.z + 0.2);
            if (m.type != FISH && lavaAt(m.x, m.y, m.z + 0.2)) { m.hp = 0; killMob(m); continue; }
            if (m.tamed) m.angry = false;               // a tamed animal never attacks the player
            if (m == mount) continue;
            if (m.type == FISH) { fishAI(m, dt); continue; }
            if (m.sit) { m.dirx = 0; m.diry = 0; mobPhysics(m, dt, 0); continue; }
            double dx = px - m.x, dy = py - m.y;
            double dp = Math.hypot(dx, dy);
            double speed;
            Mob foe = null;
            if (m.tamed) {
                if (m.foeT > 0) m.foeT--;
                if (m.foe != null && (m.foeT == 0 || m.foe.hp <= 0 || m.foe.tamed
                        || Math.hypot(m.foe.x - m.x, m.foe.y - m.y) >= 40))
                    m.foe = null;                              // the grudge ends when the foe is untamed, dead or gone
                if (fightsBack(m.type)) foe = m.foe;           // hit a tamed fighter and it hits back
            }
            if (foe == null && m.tamed && fightsBack(m.type) && threatT > 0 && threat != null && threat != m
                    && threat.hp > 0 && !threat.tamed && Math.hypot(threat.x - m.x, threat.y - m.y) < 32)
                foe = threat;                                       // a tamed fighter defends you
            if (foe == null) foe = findPrey(m);                      // dogs hunt sheep, cats hunt pigs
            if (foe != null) {
                double tx = foe.x - m.x, ty = foe.y - m.y, td = Math.hypot(tx, ty);
                if (td > 1.9) { m.dirx = tx; m.diry = ty; speed = 4.4; }
                else {
                    m.dirx = 0; m.diry = 0; speed = 0;
                    if (m.cd <= 0) { m.cd = 26; mobAttack(m, foe); }
                }
            } else if (m.panic > 0 && !m.tamed) {
                m.dirx = -dx; m.diry = -dy;                        // only wild animals run away
                speed = 3.6;
            } else if (m.angry && !m.tamed && dp < 26) {
                m.dirx = dx; m.diry = dy;
                speed = m.type == POLAR ? 3.0 : 2.9;
                if (dp < 1.8 && Math.abs(m.z - pz) < 1.7 && m.cd <= 0) {
                    m.cd = 36;
                    damage(mobDamage(m), m);
                    note = "A " + speciesName(m.type) + " attacked you";
                    noteT = 90;
                }
            } else if (m.tamed) {
                if (dp > 3.2) { m.dirx = dx; m.diry = dy; speed = m.type == HORSE ? 4.8 : 3.8; }
                else { m.dirx = 0; m.diry = 0; speed = 0; }
            } else {
                if (--m.timer <= 0) {
                    m.timer = 80 + rnd.nextInt(200);
                    if (rnd.nextDouble() < 0.35) { m.dirx = 0; m.diry = 0; }
                    else {
                        double a = rnd.nextDouble() * Math.PI * 2;
                        m.dirx = Math.cos(a); m.diry = Math.sin(a);
                    }
                }
                speed = 0.9;
                if (rnd.nextInt(1400) < 3) sound(m.type, Math.hypot(m.x - px, m.y - py));
            }
            double l = Math.hypot(m.dirx, m.diry);
            if (l > 0.0001) { m.dirx /= l; m.diry /= l; } else { m.dirx = 0; m.diry = 0; }
            if (m.dirx != 0 || m.diry != 0) {
                int axx = (int) Math.floor(m.x + m.dirx), ayy = (int) Math.floor(m.y + m.diry);
                int azz = (int) Math.floor(m.z);
                if (axx >= 0 && ayy >= 0 && azz >= 0 && axx < W && ayy < D && azz < H
                        && world[axx][ayy][azz] == WATER && waterAt(m.x, m.y, m.z + 0.9)) {
                    m.dirx = -m.dirx; m.diry = -m.diry;              // don't wade into deep water
                }
            }
            m.yaw = Math.atan2(m.diry, m.dirx);
            if (m.dirx != 0 || m.diry != 0) { faceToward(m, m.yaw, dt); m.step += speed * dt * 2.4; }
            mobPhysics(m, dt, speed);
            if (m.z < -5) { mobs.remove(i); continue; }
            if (!m.angry && !m.tamed && m.type != POLAR && m.type != WOLF && mobs.size() < 260 && rnd.nextInt(100000) < 2) {
                // very slow herd growth so the world stays alive
                spawnLand(m.type);
            }
        }
        for (int i = mobs.size() - 1; i >= 0; i--) if (mobs.get(i).hp <= 0) killMob(mobs.get(i));
    }

    void updateTargets() {
        cast();
        targetMob = null;
        tdist = 1e9;
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        double dx = Math.cos(yaw) * cp, dy = Math.sin(yaw) * cp, dz = sp;
        double ox = px, oy = py, oz = pz + 1.62;
        for (Mob m : mobs) {
            double cx = m.x, cy = m.y, cz = m.z + MHGT[m.type] * 0.5;
            double rx = cx - ox, ry = cy - oy, rz = cz - oz;
            double along = rx * dx + ry * dy + rz * dz;
            if (along <= 0.2 || along > REACH) continue;
            double perp2 = rx * rx + ry * ry + rz * rz - along * along;
            double rad = Math.max(0.45, MW[m.type] * 0.6);
            if (perp2 > rad * rad) continue;
            if (hx >= 0 && along > ht) continue;                    // a block is in the way
            if (along < tdist) { tdist = along; targetMob = m; }
        }
    }

    void updateDrops(double dt) {
        for (int i = drops.size() - 1; i >= 0; i--) {
            Drop d = drops.get(i);
            d.age++;
            d.vz -= 24 * dt;
            double nx = d.x + d.vx * dt, ny = d.y + d.vy * dt;
            int bz = (int) Math.floor(d.z);
            if (!solidAt((int) Math.floor(nx), (int) Math.floor(d.y), bz)) d.x = nx; else d.vx = -d.vx * 0.4;
            if (!solidAt((int) Math.floor(d.x), (int) Math.floor(ny), bz)) d.y = ny; else d.vy = -d.vy * 0.4;
            double nz = d.z + d.vz * dt;
            if (!solidAt((int) Math.floor(d.x), (int) Math.floor(d.y), (int) Math.floor(nz))) d.z = nz;
            else { if (d.vz < 0) { d.vz = 0; d.vx *= 0.8; d.vy *= 0.8; } }
            if (d.z < -10) { drops.remove(i); continue; }
            if (d.age > 8 && Math.hypot(d.x - px, d.y - py) < 1.7 && Math.abs(d.z - (pz + 0.8)) < 1.7) {
                give(d.id, d.n);
                note = "+" + d.n + " " + names[d.id];
                noteT = 110;
                drops.remove(i);
            }
        }
    }

    void updateAir() {
        if (underwater) {
            if (air > 0) air--;
            else if (++drownT >= 40) { drownT = 0; damage(1); note = "You are drowning!"; noteT = 90; }
        } else {
            air = 300;                                     // back at the surface the lungs refill
            drownT = 0;
        }
    }

    void updateFire() {
        boolean inL = lavaAt(px, py, pz + 0.3) || lavaAt(px, py, pz + 1.2);
        boolean inW = waterAt(px, py, pz + 0.3) || waterAt(px, py, pz + 1.2);
        if (inL) {
            if (burn <= 0) {                                // a random length of fire every time you jump in
                burn = 200 + rnd.nextInt(240);
                note = "You jumped into lava - you are on fire!";
                noteT = 130;
            } else burn = Math.max(burn, 120);
            if (++fireT >= 30) { fireT = 0; damage(2); }
        } else if (burn > 0) {
            if (inW) {
                burn = 0; fireT = 0;
                note = "The water puts the fire out";
                noteT = 110;
            } else {
                burn--;
                if (++fireT >= 40) { fireT = 0; damage(1); }
            }
        }
    }

    void updateHunger(double dt) {
        boolean moving = fwd || back || left || right;
        hunger = Math.max(0, hunger - (moving ? 0.0045 : 0.0018));
        if (hunger > 16 && hp < 20) { hp = Math.min(20, hp + 0.0035); hunger -= 0.0012; }
        if (hunger <= 0) hp -= 0.009;
        if (hp <= 0) damage(0.1);
    }

    void update() {
        double dt = 0.016;
        time++;
        if (flash > 0) flash--;
        if (msg > 0) msg--;
        if (noteT > 0) noteT--;
        if (pcd > 0) pcd--;
        if (threatT > 0 && --threatT == 0) threat = null;
        if (menu) return;
        if (mount != null) ride(dt); else physics(dt);
        updateAir();
        updateFire();
        updateTargets();
        if (mining) updateMining();
        else { progress = 0; tx = -1; }
        updateDrops(dt);
        updateMobs(dt);
        updateHunger(dt);
    }

    // ---------- software voxel renderer ----------
    int skyColor(double dx, double dy, double dz) {
        double up = Math.max(0, Math.min(1, dz * 1.25 + 0.35));
        int c = mixc(0xD6E8F8, 0x2A66C4, up * up);                       // pale horizon, deep blue overhead
        double haze = Math.max(0, 1 - Math.abs(dz) * 2.4);
        c = mixc(c, 0xE8DCC4, haze * 0.5);                                // warm haze along the horizon
        double s = dx * 0.42 + dy * 0.58 + dz * 0.70;
        if (s > 0.995) c = 0xFFFCE8;                                      // the sun
        else if (s > 0.965) c = mixc(c, 0xFFF0B8, (s - 0.965) / 0.03);
        return c;
    }

    int trace(double ox, double oy, double oz, double dx, double dy, double dz) {
        int ix = (int) Math.floor(ox), iy = (int) Math.floor(oy), iz = (int) Math.floor(oz);
        int stepX = dx >= 0 ? 1 : -1, stepY = dy >= 0 ? 1 : -1, stepZ = dz >= 0 ? 1 : -1;
        double tdx = dx != 0 ? Math.abs(1 / dx) : 1e30;
        double tdy = dy != 0 ? Math.abs(1 / dy) : 1e30;
        double tdz = dz != 0 ? Math.abs(1 / dz) : 1e30;
        double tmx = dx > 0 ? ((ix + 1) - ox) / dx : dx < 0 ? (ix - ox) / dx : 1e30;
        double tmy = dy > 0 ? ((iy + 1) - oy) / dy : dy < 0 ? (iy - oy) / dy : 1e30;
        double tmz = dz > 0 ? ((iz + 1) - oz) / dz : dz < 0 ? (iz - oz) / dz : 1e30;
        double t = 0;
        boolean wHit = false;
        double tw = 0;
        while (true) {
            int axis;
            if (tmx <= tmy && tmx <= tmz) { t = tmx; tmx += tdx; ix += stepX; axis = 0; }
            else if (tmy <= tmz) { t = tmy; tmy += tdy; iy += stepY; axis = 1; }
            else { t = tmz; tmz += tdz; iz += stepZ; axis = 2; }
            if (t > FAR || ix < 0 || iy < 0 || iz < 0 || ix >= W || iy >= D) {
                lastT = FAR;
                int sky = skyColor(dx, dy, dz);
                return wHit ? mixc(sky, 0x2A5CC8, 0.55) : sky;   // open water seen against the sky
            }
            if (iz >= H) continue;
            int id = world[ix][iy][iz];
            if (id == 0) continue;
            if (id == WATER) { if (!wHit) { wHit = true; tw = t; } continue; }
            lastT = t;
            double wx = ox + dx * t, wy = oy + dy * t, wz = oz + dz * t;
            int u, v, variant;
            if (axis == 0) {
                u = (int) ((wy - Math.floor(wy)) * 16);
                v = (int) ((1 - (wz - Math.floor(wz))) * 16);
                variant = 0;
            } else if (axis == 1) {
                u = (int) ((wx - Math.floor(wx)) * 16);
                v = (int) ((1 - (wz - Math.floor(wz))) * 16);
                variant = 0;
            } else {
                u = (int) ((wx - Math.floor(wx)) * 16);
                v = (int) ((wy - Math.floor(wy)) * 16);
                variant = stepZ > 0 ? 2 : 1;
            }
            u &= 15; v &= 15;
            int c = tex[id * 3 + variant][v * 16 + u];
            double skyL = 1 - Math.max(0, top[ix][iy] - iz) * 0.12;
            if (skyL < 0.12) skyL = 0.12;
            double gl = lm[ix][iy][iz] / 15.0;
            double lit = Math.max(skyL, gl * 1.15);
            if (lit > 1) lit = 1;
            double faceF = axis == 2 ? (stepZ < 0 ? 1.0 : 0.45) : (axis == 0 ? 0.80 : 0.66);
            c = shade(c, lit * faceF);
            double fog = Math.max(0, Math.min(0.9, (t - FAR * 0.45) / (FAR * 0.55)));
            if (fog > 0) c = mixc(c, skyColor(dx, dy, dz), fog);
            if (wHit) {
                double a = 0.22 + Math.min(0.55, (t - tw) * 0.10);
                c = mixc(c, 0x2A5CC8, a);
            }
            return c;
        }
    }

    void render() {
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        camFx = cy * cp; camFy = sy * cp; camFz = sp;
        camRx = sy; camRy = -cy;
        camUx = -cy * camFz; camUy = -sy * camFz; camUz = cp;
        camEx = px; camEy = py; camEz = pz + 1.62;
        camTanH = Math.tan(Math.toRadians(fov) / 2);
        camTanV = camTanH * RH / RW;
        for (int j = 0; j < RH; j++) {
            double vy = (1 - 2.0 * (j + 0.5) / RH) * camTanV;
            int row = j * RW;
            for (int i = 0; i < RW; i++) {
                double vx = (2.0 * (i + 0.5) / RW - 1) * camTanH;
                double dx = camFx + camRx * vx + camUx * vy;
                double dy = camFy + camRy * vx + camUy * vy;
                double dz = camFz + camUz * vy;
                double inv = 1 / Math.sqrt(dx * dx + dy * dy + dz * dz);
                pix[row + i] = trace(camEx, camEy, camEz, dx * inv, dy * inv, dz * inv);
                zbuf[row + i] = lastT;
            }
        }
        mSky = skyColor(camFx, camFy, camFz);
        for (Mob m : mobs) {
            double rx = m.x - camEx, ry = m.y - camEy, rz = m.z + MHGT[m.type] * 0.5 - camEz;
            if (rx * rx + ry * ry + rz * rz > 46 * 46) continue;              // too far to make out
            if (rx * camFx + ry * camFy + rz * camFz < -1.2) continue;        // behind the camera
            renderMob(m);
        }
        for (Drop d : drops) drawSprite(itemSprite(d.id), d.x, d.y, d.z + 0.22, 0.38, 0.38);
    }

    int[] itemSprite(int id) {
        if (id <= 0 || id >= NI) return new int[256];
        if (itemSpr[id] == null) {
            int[] s = new int[256];
            BufferedImage im = icon[id];
            if (im != null) System.arraycopy(((DataBufferInt) im.getRaster().getDataBuffer()).getData(), 0, s, 0, 256);
            itemSpr[id] = s;
        }
        return itemSpr[id];
    }

    void drawSprite(int[] s, double wx, double wy, double wz, double w, double h) {
        double rx = wx - camEx, ry = wy - camEy, rz = wz - camEz;
        double depth = rx * camFx + ry * camFy + rz * camFz;
        if (depth < 0.25) return;
        double sx = (rx * camRx + ry * camRy) / depth / camTanH;
        double sy = (rx * camUx + ry * camUy + rz * camUz) / depth / camTanV;
        double cx = (sx + 1) * 0.5 * RW;
        double cy = (1 - sy) * 0.5 * RH;
        double hp = h / depth / camTanV * (RH * 0.5);
        double wp = w / depth / camTanH * (RW * 0.5);
        int x0 = (int) Math.round(cx - wp / 2), x1 = (int) Math.round(cx + wp / 2);
        int y0 = (int) Math.round(cy - hp / 2), y1 = (int) Math.round(cy + hp / 2);
        if (x1 < 0 || y1 < 0 || x0 >= RW || y0 >= RH) return;
        if (x1 <= x0) x1 = x0 + 1;
        if (y1 <= y0) y1 = y0 + 1;
        for (int y = Math.max(0, y0); y < Math.min(RH, y1); y++) {
            int ty = (y - y0) * 16 / (y1 - y0);
            int off = (ty & 15) * 16;
            for (int x = Math.max(0, x0); x < Math.min(RW, x1); x++) {
                int c = s[off + (((x - x0) * 16 / (x1 - x0)) & 15)];
                if ((c >>> 24) == 0) continue;
                int idx = y * RW + x;
                if (depth > zbuf[idx]) continue;
                pix[idx] = c & 0xFFFFFF;
                zbuf[idx] = depth;
            }
        }
    }

    // ---------- 3D mob models ----------
    // A mob is a handful of solid boxes rotated to the way it is walking, so it has real depth instead of a flat
    // sprite, it turns around, and the whole thing flashes red for a second after it takes damage.
    static final int[][] BOXF = {{1, 3, 7, 5}, {0, 4, 6, 2}, {4, 5, 7, 6}, {0, 2, 3, 1}, {2, 6, 7, 3}, {0, 1, 5, 4}};
    static final double[][] BOXN = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
    static final double[] BOXL = {1.0, 0.42, 0.92, 0.70, 0.84, 0.62};     // face shading: top, bottom, front, back, sides

    void faceToward(Mob m, double target, double dt) {
        double d = target - m.face;
        while (d > Math.PI) d -= Math.PI * 2;
        while (d < -Math.PI) d += Math.PI * 2;
        double turn = 8 * dt;                                                // about 110 degrees a second
        if (d > turn) d = turn;
        else if (d < -turn) d = -turn;
        m.face += d;
    }

    // one box in the mob's own space: f = forward, s = sideways, z = up (all relative to the mob's feet)
    void mBox(double f0, double f1, double s0, double s1, double z0, double z1, int c) {
        f0 *= mScale; f1 *= mScale; s0 *= mScale; s1 *= mScale; z0 *= mScale; z1 *= mScale;
        double ca = Math.cos(mAng), sa = Math.sin(mAng);
        double[][] v = new double[8][3];
        for (int k = 0; k < 8; k++) {
            double f = (k & 4) != 0 ? f1 : f0;
            double s = (k & 2) != 0 ? s1 : s0;
            double z = (k & 1) != 0 ? z1 : z0;
            double wx = mOx + f * ca + s * sa, wy = mOy + f * sa - s * ca, wz = mOz + z;
            double rx = wx - camEx, ry = wy - camEy, rz = wz - camEz;
            double dep = rx * camFx + ry * camFy + rz * camFz;
            if (dep < 0.1) return;                                          // straddles the camera: skip the box
            double rgt = rx * camRx + ry * camRy, up = rx * camUx + ry * camUy + rz * camUz;
            v[k][0] = (rgt / dep / camTanH + 1) * 0.5 * RW;
            v[k][1] = (1 - up / dep / camTanV) * 0.5 * RH;
            v[k][2] = Math.sqrt(rx * rx + ry * ry + rz * rz);               // zbuf holds camera distance
        }
        double cf = (f0 + f1) * 0.5, cs = (s0 + s1) * 0.5, cz = (z0 + z1) * 0.5;
        for (int fi = 0; fi < 6; fi++) {
            double nf = BOXN[fi][0], ns = BOXN[fi][1], nz = BOXN[fi][2];
            double lf = cf, ls = cs, lz = cz;
            if (nf > 0) lf = f1; else if (nf < 0) lf = f0;
            else if (ns > 0) ls = s1; else if (ns < 0) ls = s0;
            else if (nz > 0) lz = z1; else lz = z0;
            double wx = mOx + lf * ca + ls * sa, wy = mOy + lf * sa - ls * ca, wz = mOz + lz;
            double nx = nf * ca + ns * sa, ny = nf * sa - ns * ca;
            if (nx * (camEx - wx) + ny * (camEy - wy) + nz * (camEz - wz) <= 0) continue;   // facing away
            int[] q = BOXF[fi];
            double d = (v[q[0]][2] + v[q[1]][2] + v[q[2]][2] + v[q[3]][2]) * 0.25;
            int col = shade(c, BOXL[fi]);
            if (mTint > 0) col = mixc(col, 0xFF2A18, mTint);                // hurt glow
            double fog = Math.max(0, Math.min(0.9, (d - FAR * 0.45) / (FAR * 0.55)));
            if (fog > 0) col = mixc(col, mSky, fog);
            mTri(v[q[0]], v[q[1]], v[q[2]], col);
            mTri(v[q[0]], v[q[2]], v[q[3]], col);
        }
    }

    void mTri(double[] a, double[] b, double[] c, int col) {
        double x0 = a[0], y0 = a[1], x1 = b[0], y1 = b[1], x2 = c[0], y2 = c[1];
        double den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2);
        if (den < 0) {                                                      // keep one winding so the edge tests work
            double[] t = b; b = c; c = t;
            x1 = b[0]; y1 = b[1]; x2 = c[0]; y2 = c[1]; den = -den;
        }
        if (den < 1e-9) return;
        int minX = (int) Math.max(0, Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = (int) Math.min(RW - 1, Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = (int) Math.max(0, Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = (int) Math.min(RH - 1, Math.ceil(Math.max(y0, Math.max(y1, y2))));
        if (minX > maxX || minY > maxY) return;
        double ia = 1 / a[2], ib = 1 / b[2], ic = 1 / c[2];
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                double sx = x + 0.5, sy = y + 0.5;
                double w0 = ((y1 - y2) * (sx - x2) + (x2 - x1) * (sy - y2)) / den;
                if (w0 < 0) continue;
                double w1 = ((y2 - y0) * (sx - x2) + (x0 - x2) * (sy - y2)) / den;
                if (w1 < 0) continue;
                double w2 = 1 - w0 - w1;
                if (w2 < 0) continue;
                double iz = w0 * ia + w1 * ib + w2 * ic;
                if (iz <= 0) continue;
                double d = 1 / iz;
                int idx = y * RW + x;
                if (d >= zbuf[idx]) continue;
                pix[idx] = col;
                zbuf[idx] = d;
            }
        }
    }

    // four legs with a walking swing
    void mLegs(double len, double wid, double h, double t, double sw, int c) {
        double ff = len * 0.32, fs = wid * 0.34;
        mBox(ff - t / 2 + sw, ff + t / 2 + sw, fs - t / 2, fs + t / 2, 0, h, c);
        mBox(-ff - t / 2 - sw, -ff + t / 2 - sw, fs - t / 2, fs + t / 2, 0, h, c);
        mBox(ff - t / 2 - sw, ff + t / 2 - sw, -fs - t / 2, -fs + t / 2, 0, h, c);
        mBox(-ff - t / 2 + sw, -ff + t / 2 + sw, -fs - t / 2, -fs + t / 2, 0, h, c);
    }

    // a pair of eyes sitting just proud of a head's front face, so every animal has a readable face
    void mEyes(double f, double hw, double z, double sz, int c) {
        mBox(f, f + 0.02, -hw - sz, -hw, z, z + sz, c);
        mBox(f, f + 0.02, hw, hw + sz, z, z + sz, c);
    }

    void renderMob(Mob m) {
        mAng = m.face;
        mOx = m.x; mOy = m.y; mOz = m.z;
        mScale = m.type == COW ? 1.24 : m.type == HORSE ? 1.18 : 1;         // cows and horses are the big animals
        mTint = m.hurt > 0 ? Math.min(0.8, 0.25 + 0.55 * m.hurt / 60.0) : 0;
        double sw = Math.sin(m.step) * 0.15;
        switch (m.type) {
            case PIG: {
                mLegs(0.84, 0.58, 0.22, 0.13, sw, 0xD08C8C);
                mBox(-0.42, 0.42, -0.29, 0.29, 0.22, 0.62, 0xE8A0A0);
                mBox(0.40, 0.66, -0.23, 0.23, 0.31, 0.66, 0xE8A0A0);
                mBox(0.64, 0.74, -0.11, 0.11, 0.37, 0.51, 0xC07070);
                mBox(0.74, 0.77, -0.07, -0.03, 0.42, 0.46, 0x503030);        // nostrils
                mBox(0.74, 0.77, 0.03, 0.07, 0.42, 0.46, 0x503030);
                mEyes(0.665, 0.13, 0.54, 0.05, 0x2A1414);                    // eyes
                mBox(0.40, 0.56, -0.29, -0.20, 0.62, 0.77, 0xC07070);        // ears
                mBox(0.40, 0.56, 0.20, 0.29, 0.62, 0.77, 0xC07070);
                mBox(-0.50, -0.42, -0.03, 0.03, 0.44, 0.51, 0xC07070);
                break;
            }
            case COW: {
                mLegs(0.96, 0.62, 0.38, 0.14, sw, 0xDCDCDC);
                mBox(-0.48, 0.48, -0.31, 0.31, 0.38, 0.80, 0xE8E8E8);
                mBox(-0.20, 0.16, 0.31, 0.325, 0.48, 0.72, 0x303030);
                mBox(-0.02, 0.30, -0.325, -0.31, 0.44, 0.68, 0x303030);
                mBox(0.46, 0.72, -0.20, 0.20, 0.50, 0.86, 0xE8E8E8);
                mBox(0.70, 0.82, -0.12, 0.12, 0.54, 0.66, 0xC8A090);
                mBox(0.82, 0.85, -0.075, -0.035, 0.565, 0.605, 0x604040);    // nostrils
                mBox(0.82, 0.85, 0.035, 0.075, 0.565, 0.605, 0x604040);
                mEyes(0.725, 0.145, 0.70, 0.055, 0x241010);                  // eyes
                mBox(0.46, 0.60, -0.30, -0.20, 0.86, 0.94, 0xE8E8E8);        // ears
                mBox(0.46, 0.60, 0.20, 0.30, 0.86, 0.94, 0xE8E8E8);
                mBox(0.50, 0.60, -0.22, -0.17, 0.94, 1.06, 0xB8A070);        // horns
                mBox(0.50, 0.60, 0.17, 0.22, 0.94, 1.06, 0xB8A070);
                mBox(-0.56, -0.48, -0.03, 0.03, 0.58, 0.72, 0x303030);
                break;
            }
            case SHEEP: {
                mLegs(0.90, 0.66, 0.30, 0.13, sw, 0xB8B8B8);
                mBox(-0.45, 0.45, -0.33, 0.33, 0.30, 0.76, 0xF0F0F0);
                mBox(-0.32, -0.10, -0.36, 0.36, 0.42, 0.60, 0xF8F8F8);
                mBox(0.02, 0.24, -0.37, 0.37, 0.50, 0.66, 0xF8F8F8);
                mBox(0.42, 0.64, -0.19, 0.19, 0.40, 0.78, 0xD8C0A8);
                mBox(0.60, 0.70, -0.10, 0.10, 0.46, 0.58, 0xC8B098);
                mEyes(0.645, 0.125, 0.63, 0.045, 0x201810);                  // eyes
                mBox(0.70, 0.72, -0.035, 0.035, 0.50, 0.54, 0x503030);       // nose
                mBox(0.44, 0.54, -0.25, -0.19, 0.78, 0.86, 0xC8C8C8);
                mBox(0.44, 0.54, 0.19, 0.25, 0.78, 0.86, 0xC8C8C8);
                break;
            }
            case CHICKEN: {
                mBox(-0.03, 0.03, -0.06, -0.02, 0, 0.18, 0xE8B020);
                mBox(-0.03, 0.03, 0.02, 0.06, 0, 0.18, 0xE8B020);
                mBox(-0.18, 0.16, -0.13, 0.13, 0.17, 0.44, 0xFAFAFA);
                mBox(-0.20, 0.10, -0.16, -0.12, 0.22, 0.40, 0xF0F0F0);
                mBox(-0.20, 0.10, 0.12, 0.16, 0.22, 0.40, 0xF0F0F0);
                mBox(0.08, 0.24, -0.09, 0.09, 0.44, 0.62, 0xFAFAFA);
                mEyes(0.245, 0.05, 0.545, 0.028, 0x1A1A1A);                  // eyes
                mBox(0.11, 0.21, -0.04, 0.04, 0.62, 0.70, 0xD02020);
                mBox(0.24, 0.33, -0.05, 0.05, 0.48, 0.54, 0xE8B020);
                mBox(-0.32, -0.18, -0.06, 0.06, 0.34, 0.50, 0xF0F0F0);
                break;
            }
            case HORSE: {
                mLegs(1.10, 0.46, 0.62, 0.12, sw, 0x6A401F);
                mBox(-0.55, 0.55, -0.23, 0.23, 0.62, 1.12, 0x8A5A38);
                mBox(0.42, 0.64, -0.16, 0.16, 0.82, 1.34, 0x8A5A38);
                mBox(0.56, 0.94, -0.14, 0.14, 1.20, 1.48, 0x8A5A38);
                mBox(0.90, 1.02, -0.09, 0.09, 1.24, 1.34, 0x6A401F);
                mBox(0.44, 0.62, -0.04, 0.04, 1.34, 1.44, 0x3A2414);          // mane
                mEyes(0.945, 0.10, 1.36, 0.05, 0x201008);                    // eyes
                mBox(0.58, 0.63, -0.14, -0.09, 1.48, 1.66, 0x8A5A38);        // sharp ears
                mBox(0.58, 0.63, 0.09, 0.14, 1.48, 1.66, 0x8A5A38);
                mBox(1.02, 1.05, -0.06, -0.02, 1.27, 1.31, 0x3A2414);        // nostrils
                mBox(1.02, 1.05, 0.02, 0.06, 1.27, 1.31, 0x3A2414);
                mBox(-0.66, -0.55, -0.05, 0.05, 0.64, 0.98, 0x3A2414);
                break;
            }
            case WOLF: {
                mLegs(0.84, 0.32, 0.36, 0.11, sw, 0x7A828F);
                mBox(-0.42, 0.42, -0.16, 0.16, 0.36, 0.70, 0x9AA2B0);
                mBox(0.40, 0.64, -0.15, 0.15, 0.44, 0.80, 0x9AA2B0);
                mBox(0.62, 0.76, -0.09, 0.09, 0.48, 0.62, 0x606878);
                mBox(0.76, 0.79, -0.045, 0.045, 0.555, 0.60, 0x101010);      // nose
                mEyes(0.645, 0.11, 0.66, 0.045, 0xC8A020);                   // eyes
                mBox(0.70, 0.74, -0.05, -0.03, 0.48, 0.53, 0xF0F0E8);        // fangs
                mBox(0.70, 0.74, 0.03, 0.05, 0.48, 0.53, 0xF0F0E8);
                mBox(0.42, 0.50, -0.18, -0.12, 0.78, 0.90, 0x606878);
                mBox(0.42, 0.50, 0.12, 0.18, 0.78, 0.90, 0x606878);
                mBox(-0.58, -0.42, -0.05, 0.05, 0.42, 0.66, 0x9AA2B0);
                break;
            }
            case POLAR: {
                mLegs(1.06, 0.56, 0.42, 0.17, sw, 0xE0E6EE);
                mBox(-0.53, 0.53, -0.28, 0.28, 0.42, 0.90, 0xF0F4F8);
                mBox(0.50, 0.80, -0.22, 0.22, 0.52, 1.04, 0xF0F4F8);
                mBox(0.78, 0.90, -0.11, 0.11, 0.60, 0.74, 0xD8DEE8);
                mBox(0.90, 0.93, -0.05, 0.05, 0.675, 0.72, 0x202020);        // nose
                mEyes(0.805, 0.165, 0.84, 0.05, 0x241A14);                   // eyes
                mBox(0.54, 0.62, -0.24, -0.17, 1.04, 1.14, 0xD8DEE8);
                mBox(0.54, 0.62, 0.17, 0.24, 1.04, 1.14, 0xD8DEE8);
                mBox(-0.62, -0.53, -0.06, 0.06, 0.48, 0.66, 0xF0F4F8);
                break;
            }
            case CAT: {
                mLegs(0.48, 0.26, 0.22, 0.08, sw, 0xC08030);
                mBox(-0.24, 0.24, -0.13, 0.13, 0.22, 0.46, 0xE0A040);
                mBox(0.22, 0.40, -0.12, 0.12, 0.29, 0.58, 0xE0A040);
                mBox(0.38, 0.44, -0.06, 0.06, 0.34, 0.42, 0xC08030);
                mBox(0.44, 0.46, -0.02, 0.02, 0.375, 0.405, 0xE89090);       // nose
                mEyes(0.405, 0.085, 0.46, 0.035, 0x50C030);                  // green eyes
                mBox(0.24, 0.30, -0.13, -0.08, 0.58, 0.68, 0xC08030);
                mBox(0.24, 0.30, 0.08, 0.13, 0.58, 0.68, 0xC08030);
                mBox(-0.32, -0.24, -0.03, 0.03, 0.36, 0.46, 0xE0A040);
                mBox(-0.38, -0.30, -0.03, 0.03, 0.44, 0.56, 0xE0A040);
                break;
            }
            case PANDA: {
                mLegs(0.90, 0.58, 0.26, 0.16, sw, 0x202020);
                mBox(-0.45, 0.45, -0.29, 0.29, 0.26, 0.76, 0xF8F8F8);
                mBox(0.42, 0.66, -0.23, 0.23, 0.42, 0.96, 0xF8F8F8);
                mBox(0.64, 0.74, -0.10, 0.10, 0.48, 0.60, 0xD8D8D8);
                mBox(0.44, 0.56, -0.26, -0.17, 0.96, 1.08, 0x202020);
                mBox(0.44, 0.56, 0.17, 0.26, 0.96, 1.08, 0x202020);
                mBox(0.655, 0.675, -0.17, -0.05, 0.72, 0.86, 0x202020);
                mBox(0.655, 0.675, 0.05, 0.17, 0.72, 0.86, 0x202020);
                mBox(0.675, 0.70, -0.145, -0.09, 0.775, 0.825, 0xEAEAEA);    // eyes
                mBox(0.675, 0.70, 0.09, 0.145, 0.775, 0.825, 0xEAEAEA);
                mBox(0.635, 0.66, -0.05, 0.05, 0.60, 0.64, 0x202020);        // nose
                mBox(-0.12, 0.22, 0.285, 0.305, 0.28, 0.52, 0x202020);
                mBox(-0.12, 0.22, -0.305, -0.285, 0.28, 0.52, 0x202020);
                break;
            }
            case FISH: {
                int c = FISHC[Math.floorMod(m.var, 5)];
                int d = shade(c, 0.72);
                mBox(-0.18, 0.16, -0.09, 0.09, 0.06, 0.28, c);
                mBox(-0.30, -0.18, -0.02, 0.02, 0.10, 0.26, d);
                mBox(-0.10, 0.06, -0.01, 0.01, 0.28, 0.34, d);
                mBox(-0.10, 0.06, -0.01, 0.01, 0.00, 0.06, d);
                mBox(0.12, 0.17, -0.105, -0.085, 0.16, 0.22, 0x101010);
                mBox(0.12, 0.17, 0.085, 0.105, 0.16, 0.22, 0x101010);
                break;
            }
            default:
                mLegs(0.84, 0.58, 0.22, 0.13, sw, 0xD08C8C);
                mBox(-0.42, 0.42, -0.29, 0.29, 0.22, 0.62, 0xE8A0A0);
                break;
        }
    }

    // ---------- sound: every noise is generated here, there are no sound files ----------
    static final int SR = 22050;                       // sample rate
    long lastSoundMs;

    static class Snd implements Runnable {
        byte[] b;
        Snd(byte[] b) { this.b = b; }
        public void run() {
            try {
                AudioFormat f = new AudioFormat(SR, 16, 1, true, false);
                SourceDataLine line = (SourceDataLine) AudioSystem.getLine(new DataLine.Info(SourceDataLine.class, f));
                line.open(f, Math.min(Math.max(1024, b.length), 16384));
                line.start();
                line.write(b, 0, b.length);
                line.drain();
                line.stop();
                line.close();
            } catch (Throwable t) { }                    // no sound card: the game still runs
        }
    }

    // kind is a mob type, or -1 for the player
    void sound(int kind, double dist) {
        long now = System.currentTimeMillis();
        if (now - lastSoundMs < 320) return;             // never let a crowd of animals turn into a racket
        double vol = 1.0 / (1.0 + Math.max(0, dist) / 8.0);
        if (vol < 0.14) return;
        lastSoundMs = now;
        final byte[] b = voice(kind, vol);
        if (b == null) return;
        Thread t = new Thread(new Snd(b));
        t.setDaemon(true);
        t.start();
    }

    byte[] voice(int kind, double vol) {
        double dur;
        switch (kind) {
            case PIG: dur = 0.24; break;
            case COW: dur = 0.80; break;
            case SHEEP: dur = 0.50; break;
            case CHICKEN: dur = 0.32; break;
            case HORSE: dur = 0.75; break;
            case WOLF: dur = 0.20; break;
            case POLAR: dur = 0.90; break;
            case CAT: dur = 0.55; break;
            case PANDA: dur = 0.34; break;
            case FISH: return null;
            default: dur = 0.25; break;                  // the player
        }
        int n = (int) (SR * dur);
        byte[] out = new byte[n * 2];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, p = t / dur;
            double f, amp, nz = rnd.nextDouble() * 2 - 1;
            switch (kind) {
                case PIG:                                // oink: a short buzzy grunt
                    f = 170 + 40 * Math.sin(p * Math.PI);
                    amp = 0.50 * Math.sin(Math.PI * p) * (0.7 + 0.3 * Math.sin(t * 90));
                    break;
                case COW:                                // moo: long and low
                    f = 150 - 40 * p;
                    amp = 0.50 * Math.sin(Math.PI * Math.min(1, p * 1.15)) * (0.75 + 0.25 * Math.sin(t * 7));
                    break;
                case SHEEP:                              // baa: a wobbly bleat
                    f = 520 + 60 * Math.sin(t * 30);
                    amp = 0.45 * Math.sin(Math.PI * p) * (0.55 + 0.45 * Math.sin(t * 2 * Math.PI * 9));
                    break;
                case CHICKEN:                            // cluck: two short clicks
                    f = 880 + 160 * Math.sin(p * Math.PI * 4);
                    amp = 0.35 * (p < 0.35 ? Math.sin(Math.PI * p / 0.35) : p < 0.6 ? 0 : Math.sin(Math.PI * (p - 0.6) / 0.4));
                    break;
                case HORSE:                              // neigh: a falling whinny with a trill
                    f = 720 - 380 * p + 40 * Math.sin(t * 2 * Math.PI * 11);
                    amp = 0.45 * Math.sin(Math.PI * Math.min(1, p * 1.1)) * (0.6 + 0.4 * Math.sin(t * 2 * Math.PI * 17));
                    break;
                case WOLF:                               // bark: a short, hard yap
                    f = 260 - 90 * p;
                    amp = 0.60 * Math.sin(Math.PI * Math.min(1, p * 2.2));
                    break;
                case POLAR:                              // roar: deep and rough
                    f = 95 + 30 * Math.sin(p * 6);
                    amp = 0.62 * Math.sin(Math.PI * Math.min(1, p * 1.05)) * (0.65 + 0.35 * Math.sin(t * 2 * Math.PI * 5));
                    break;
                case CAT:                                // meow: rises, then falls away
                    f = p < 0.3 ? 470 + 430 * p / 0.3 : 900 - 480 * (p - 0.3) / 0.7;
                    amp = 0.42 * Math.sin(Math.PI * Math.min(1, p * 1.15)) * (0.8 + 0.2 * Math.sin(t * 2 * Math.PI * 7));
                    break;
                case PANDA:                              // huff
                    f = 130;
                    amp = 0.45 * Math.sin(Math.PI * Math.min(1, p * 1.6)) * (0.5 + 0.5 * Math.abs(nz));
                    break;
                default:                                 // the player: a short grunt
                    f = 300 - 120 * p;
                    amp = 0.40 * Math.sin(Math.PI * p);
                    break;
            }
            ph += 2 * Math.PI * f / SR;
            double v = Math.sin(ph) + 0.32 * Math.sin(2 * ph) + 0.12 * Math.sin(3 * ph);
            v = v * 0.7 + nz * 0.1;                      // a little grit so the voices are not pure tones
            v *= amp * vol;
            if (v > 1) v = 1; else if (v < -1) v = -1;
            short s = (short) (v * 26000);
            out[i * 2] = (byte) (s & 255);
            out[i * 2 + 1] = (byte) ((s >> 8) & 255);
        }
        return out;
    }

    // ---------- HUD ----------
    static final int M_GRID_X = 140, M_GRID_Y = 90, M_CELL = 42, M_COLS = 8, M_ROWS = 6;
    static final int M_CRAFT_X = 500, M_CRAFT_Y = 92, M_ROW = 22;

    ArrayList<Integer> invItems() {
        ArrayList<Integer> a = new ArrayList<>();
        for (int id = 1; id < NI; id++) if (inv[id] > 0 && names[id] != null) a.add(id);
        return a;
    }

    boolean canCraft(int[] r) {
        for (int i = 2; i + 1 < r.length; i += 2) if (inv[r[i]] < r[i + 1]) return false;
        return true;
    }

    void craft(int[] r) {
        if (!canCraft(r)) return;
        for (int i = 2; i + 1 < r.length; i += 2) inv[r[i]] -= r[i + 1];
        give(r[0], r[1]);
        for (int i = 0; i < 9; i++) if (slot[i] != 0 && inv[slot[i]] <= 0) slot[i] = 0;
        note = "Crafted " + names[r[0]];
        noteT = 110;
    }

    void dropSelected() {
        int id = slot[sel];
        if (id == 0 || inv[id] <= 0) return;
        inv[id]--;
        spawnDrop((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz + 0.5), id, 1);
        if (inv[id] <= 0) slot[sel] = 0;
    }

    void bubble(Graphics2D g, int x, int y, boolean full) {
        g.setColor(new Color(20, 30, 50));
        g.fillOval(x, y, 7, 7);
        if (full) {
            g.setColor(new Color(170, 220, 255));
            g.fillOval(x + 1, y + 1, 5, 5);
            g.setColor(new Color(255, 255, 255, 210));
            g.fillOval(x + 2, y + 2, 2, 2);
        }
    }

    void heart(Graphics2D g, int x, int y, boolean full, boolean half) {
        g.setColor(new Color(60, 20, 20));
        g.fillOval(x, y, 6, 5);
        g.fillOval(x + 5, y, 6, 5);
        g.fillPolygon(new int[]{x, x + 11, x + 5}, new int[]{y + 3, y + 3, y + 11}, 3);
        if (full || half) {
            g.setColor(new Color(214, 32, 44));
            if (half) {
                g.fillOval(x, y, 5, 5);
                g.fillPolygon(new int[]{x, x + 5, x + 5}, new int[]{y + 3, y + 3, y + 11}, 3);
            } else {
                g.fillOval(x, y, 6, 5);
                g.fillOval(x + 5, y, 6, 5);
                g.fillPolygon(new int[]{x, x + 11, x + 5}, new int[]{y + 3, y + 3, y + 11}, 3);
            }
        }
    }

    void drumstick(Graphics2D g, int x, int y, boolean full) {
        g.setColor(new Color(45, 32, 20));
        g.fillOval(x, y, 8, 8);
        g.fillRect(x + 6, y + 4, 5, 3);
        if (full) {
            g.setColor(new Color(200, 120, 50));
            g.fillOval(x, y, 8, 8);
            g.fillRect(x + 6, y + 4, 4, 2);
        }
    }

    void drawHud(Graphics2D g) {
        int hbX = 480 - 9 * 27 / 2, hbY = 452;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        // crosshair
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRect(480 - 8, 249, 16, 3);
        g.fillRect(479, 241, 3, 16);
        g.setColor(new Color(255, 255, 255, 220));
        g.fillRect(480 - 7, 250, 14, 1);
        g.fillRect(480, 242, 1, 14);
        // mining progress
        if (progress > 0 && hx >= 0) {
            int id = world[hx][hy][hz];
            if (id > 0 && hard[id] > 0) {
                int w = (int) Math.min(46, 46.0 * progress / hard[id]);
                g.setColor(new Color(0, 0, 0, 160));
                g.fillRect(480 - 24, 268, 48, 6);
                g.setColor(new Color(230, 230, 160));
                g.fillRect(480 - 23, 269, w, 4);
            }
        }
        // hearts and hunger
        for (int i = 0; i < 10; i++) {
            boolean full = hp > i * 2 + 0.001;
            boolean half = !full && hp > i * 2 - 1 + 0.001;
            heart(g, hbX + i * 12, hbY - 15, full, half);
            drumstick(g, hbX + 234 - 110 + i * 12, hbY - 16, hunger > i * 2 + 0.001);
        }
        // air bubbles, shown only once you have been under water
        if (air < 300) {
            for (int i = 0; i < 10; i++) bubble(g, hbX + i * 12, hbY - 26, air > i * 30 + 0.001);
        }
        // hotbar
        for (int i = 0; i < 9; i++) {
            int x = hbX + i * 27;
            g.setColor(new Color(20, 20, 24, 170));
            g.fillRect(x, hbY, 25, 25);
            g.setColor(i == sel ? new Color(255, 235, 120) : new Color(140, 140, 150, 200));
            g.drawRect(x, hbY, 25, 25);
            if (i == sel) g.drawRect(x - 1, hbY - 1, 27, 27);
            int id = slot[i];
            if (id > 0 && inv[id] > 0 && icon[id] != null) {
                g.drawImage(icon[id], x + 2, hbY + 2, 21, 21, null);
                if (inv[id] > 1) {
                    g.setFont(new Font("Monospaced", Font.BOLD, 11));
                    g.setColor(Color.BLACK);
                    g.drawString("" + inv[id], x + 15, hbY + 24);
                    g.setColor(Color.WHITE);
                    g.drawString("" + inv[id], x + 14, hbY + 23);
                }
            }
        }
        int id = slot[sel];
        g.setFont(new Font("Monospaced", Font.BOLD, 12));
        String nm = id > 0 ? names[id] + (inv[id] > 0 ? "" : " (empty)") : "";
        g.setColor(new Color(0, 0, 0, 170));
        g.drawString(nm, hbX + 1, hbY - 22);
        g.setColor(Color.WHITE);
        g.drawString(nm, hbX, hbY - 23);
        // messages
        if (noteT > 0 && note.length() > 0) {
            g.setFont(new Font("Monospaced", Font.BOLD, 13));
            int w = g.getFontMetrics().stringWidth(note);
            g.setColor(new Color(0, 0, 0, 150));
            g.fillRect(480 - w / 2 - 6, 412, w + 12, 20);
            g.setColor(new Color(255, 245, 210));
            g.drawString(note, 480 - w / 2, 426);
        }
        if (mount != null) {
            g.setFont(new Font("Monospaced", Font.PLAIN, 11));
            g.setColor(new Color(240, 240, 240, 200));
            g.drawString("riding - right-click to dismount", 480 - 90, 440);
        }
        if (underwater) {
            g.setColor(new Color(20, 60, 160, 70));
            g.fillRect(0, 0, 960, 500);
        }
        if (flash > 0) {
            g.setColor(new Color(190, 20, 20, Math.min(150, flash * 12)));
            g.fillRect(0, 0, 960, 500);
        }
        if (burn > 0) {                                    // on fire: a red tint that flickers
            int a = 55 + (int) (40 * Math.abs(Math.sin(time * 0.18))) + (flash > 0 ? 30 : 0);
            g.setColor(new Color(225, 60, 10, Math.min(175, a)));
            g.fillRect(0, 0, 960, 500);
        }
        // coordinates and time, small corner text
        g.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g.setColor(new Color(255, 255, 255, 150));
        g.drawString(String.format("x %.1f  y %.1f  z %.1f   fov %.0f", px, py, pz, fov), 10, 18);
        g.drawString("E inventory   G drop   [ ] fov", 10, 32);
        if (menu) drawMenu(g);
    }

    void drawMenu(Graphics2D g) {
        g.setColor(new Color(0, 0, 0, 190));
        g.fillRect(0, 0, 960, 500);
        g.setColor(new Color(38, 38, 46));
        g.fillRoundRect(118, 40, 724, 420, 18, 18);
        g.setColor(new Color(100, 100, 120));
        g.drawRoundRect(118, 40, 724, 420, 18, 18);
        g.setFont(new Font("Monospaced", Font.BOLD, 17));
        g.setColor(new Color(255, 230, 150));
        g.drawString("INVENTORY", M_GRID_X, 72);
        g.setColor(new Color(150, 150, 170));
        g.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g.drawString("click an item to put it in hotbar slot " + (sel + 1), M_GRID_X, 84);
        ArrayList<Integer> items = invItems();
        for (int i = 0; i < M_COLS * M_ROWS; i++) {
            int cx = M_GRID_X + (i % M_COLS) * M_CELL;
            int cy = M_GRID_Y + (i / M_COLS) * M_CELL;
            g.setColor(new Color(25, 25, 30));
            g.fillRect(cx, cy, M_CELL - 4, M_CELL - 4);
            g.setColor(new Color(80, 80, 95));
            g.drawRect(cx, cy, M_CELL - 4, M_CELL - 4);
            if (i < items.size()) {
                int iid = items.get(i);
                if (icon[iid] != null) g.drawImage(icon[iid], cx + 4, cy + 4, 30, 30, null);
                g.setFont(new Font("Monospaced", Font.BOLD, 10));
                g.setColor(Color.BLACK);
                g.drawString("" + inv[iid], cx + 25, cy + 36);
                g.setColor(Color.WHITE);
                g.drawString("" + inv[iid], cx + 24, cy + 35);
            }
        }
        g.setFont(new Font("Monospaced", Font.BOLD, 17));
        g.setColor(new Color(255, 230, 150));
        g.drawString("CRAFTING", M_CRAFT_X, 72);
        for (int r = 0; r < rec.length; r++) {
            int[] rr = rec[r];
            int y = M_CRAFT_Y + r * M_ROW;
            boolean ok = canCraft(rr);
            g.setColor(ok ? new Color(38, 60, 40) : new Color(40, 34, 34));
            g.fillRect(M_CRAFT_X, y, 320, M_ROW - 3);
            g.setColor(ok ? new Color(120, 220, 140) : new Color(110, 90, 90));
            g.drawRect(M_CRAFT_X, y, 320, M_ROW - 3);
            if (icon[rr[0]] != null) g.drawImage(icon[rr[0]], M_CRAFT_X + 2, y + 1, 16, 16, null);
            g.setFont(new Font("Monospaced", Font.BOLD, 11));
            g.setColor(ok ? Color.WHITE : new Color(150, 140, 140));
            g.drawString(names[rr[0]] + " x" + rr[1], M_CRAFT_X + 22, y + 13);
            StringBuilder sb = new StringBuilder();
            for (int k = 2; k + 1 < rr.length; k += 2) {
                if (sb.length() > 0) sb.append(" + ");
                sb.append(rr[k + 1]).append(" ").append(names[rr[k]]);
            }
            g.setFont(new Font("Monospaced", Font.PLAIN, 9));
            g.setColor(ok ? new Color(190, 220, 190) : new Color(160, 130, 130));
            int tw = g.getFontMetrics().stringWidth(sb.toString());
            g.drawString(sb.toString(), M_CRAFT_X + 312 - tw, y + 13);
        }
        g.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g.setColor(new Color(180, 180, 190));
        g.drawString("E or ESC closes", M_CRAFT_X, 448);
    }

    void menuClick(int x, int y) {
        int col = (x - M_GRID_X) / M_CELL, row = (y - M_GRID_Y) / M_CELL;
        if (x >= M_GRID_X && y >= M_GRID_Y && col >= 0 && col < M_COLS && row >= 0 && row < M_ROWS) {
            int idx = row * M_COLS + col;
            ArrayList<Integer> items = invItems();
            if (idx < items.size()) {
                int id = items.get(idx);
                boolean already = false;
                for (int i = 0; i < 9; i++) if (slot[i] == id) { sel = i; already = true; }
                if (!already) slot[sel] = id;
            }
            return;
        }
        if (x >= M_CRAFT_X && x <= M_CRAFT_X + 320 && y >= M_CRAFT_Y) {
            int r = (y - M_CRAFT_Y) / M_ROW;
            if (r >= 0 && r < rec.length) craft(rec[r]);
        }
    }

    // ---------- painting and input ----------
    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        render();
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int pw = getWidth(), ph = getHeight();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, pw, ph);
        double sc = Math.min(pw / (double) RW, ph / (double) RH);
        int dw = (int) Math.round(RW * sc), dh = (int) Math.round(RH * sc);
        int ox = (pw - dw) / 2, oy = (ph - dh) / 2;
        g.drawImage(img, ox, oy, dw, dh, null);
        if (dw > 0 && dh > 0) {                                             // soft vignette, darker toward the edges
            g.setPaint(new RadialGradientPaint(new Point2D.Float(pw / 2f, ph / 2f), Math.max(dw, dh) * 0.78f,
                    new float[]{0.5f, 1f}, new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 85)}));
            g.fillRect(ox, oy, dw, dh);
        }
        Graphics2D hg = (Graphics2D) g.create();
        hg.scale(pw / 960.0, ph / 500.0);
        drawHud(hg);
        hg.dispose();
    }

    void recenter() {
        if (robot == null) return;
        try {
            Point p = getLocationOnScreen();
            robot.mouseMove(p.x + getWidth() / 2, p.y + getHeight() / 2);
        } catch (Exception ex) { }
    }

    int toHudX(int x) { return x * 960 / Math.max(1, getWidth()); }
    int toHudY(int y) { return y * 500 / Math.max(1, getHeight()); }

    public void actionPerformed(ActionEvent e) {
        update();
        repaint();
    }

    public void keyPressed(KeyEvent e) {
        lastKey = e.getKeyCode();
        switch (e.getKeyCode()) {
            case KeyEvent.VK_W: case KeyEvent.VK_UP: fwd = true; break;
            case KeyEvent.VK_S: case KeyEvent.VK_DOWN: back = true; break;
            case KeyEvent.VK_A: left = true; break;
            case KeyEvent.VK_D: right = true; break;
            case KeyEvent.VK_SPACE: jump = true; break;
            case KeyEvent.VK_Q: turnL = true; break;
            case KeyEvent.VK_R: turnR = true; break;
            case KeyEvent.VK_E:
                menu = !menu;
                grab = false;
                mining = false;
                break;
            case KeyEvent.VK_ESCAPE:
                if (menu) menu = false;
                grab = false;
                break;
            case KeyEvent.VK_G: dropSelected(); break;
            case KeyEvent.VK_OPEN_BRACKET: fov = Math.max(50, fov - 5); break;
            case KeyEvent.VK_CLOSE_BRACKET: fov = Math.min(120, fov + 5); break;
            case KeyEvent.VK_1: sel = 0; break;
            case KeyEvent.VK_2: sel = 1; break;
            case KeyEvent.VK_3: sel = 2; break;
            case KeyEvent.VK_4: sel = 3; break;
            case KeyEvent.VK_5: sel = 4; break;
            case KeyEvent.VK_6: sel = 5; break;
            case KeyEvent.VK_7: sel = 6; break;
            case KeyEvent.VK_8: sel = 7; break;
            case KeyEvent.VK_9: sel = 8; break;
            default: break;
        }
    }

    public void keyReleased(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_W: case KeyEvent.VK_UP: fwd = false; break;
            case KeyEvent.VK_S: case KeyEvent.VK_DOWN: back = false; break;
            case KeyEvent.VK_A: left = false; break;
            case KeyEvent.VK_D: right = false; break;
            case KeyEvent.VK_SPACE: jump = false; break;
            case KeyEvent.VK_Q: turnL = false; break;
            case KeyEvent.VK_R: turnR = false; break;
            default: break;
        }
    }

    public void keyTyped(KeyEvent e) { }

    public void mousePressed(MouseEvent e) {
        requestFocusInWindow();
        if (menu) { menuClick(toHudX(e.getX()), toHudY(e.getY())); return; }
        if (!grab) { grab = true; recenter(); return; }
        if (e.getButton() == MouseEvent.BUTTON1) {
            if (targetMob != null) attack(targetMob);
            else mining = true;
        } else if (e.getButton() == MouseEvent.BUTTON3) {
            shiftDown = e.isShiftDown();
            use();
            shiftDown = false;
        }
    }

    public void mouseReleased(MouseEvent e) {
        if (e.getButton() == MouseEvent.BUTTON1) mining = false;
    }

    public void mouseMoved(MouseEvent e) {
        if (!grab || menu) return;
        int cx = getWidth() / 2, cy = getHeight() / 2;
        int dx = e.getX() - cx, dy = e.getY() - cy;
        if (dx == 0 && dy == 0) return;
        yaw -= dx * SENS * 2;                 // move the mouse right and the view turns right
        pitch -= dy * SENS * 2;
        pitch = Math.max(-1.55, Math.min(1.55, pitch));
        recenter();
    }

    public void mouseDragged(MouseEvent e) { mouseMoved(e); }
    public void mouseClicked(MouseEvent e) { }
    public void mouseEntered(MouseEvent e) { }
    public void mouseExited(MouseEvent e) { if (!menu) grab = false; }

    /** Opens the game window. Run this class in BlueJ (void main(String[] args)) or with:
     *  javac Mine.java &amp;&amp; java Mine */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                JFrame f = new JFrame("Mine");
                Mine game = new Mine();
                f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                f.setContentPane(game);
                f.pack();
                f.setResizable(false);
                f.setLocationRelativeTo(null);
                f.setVisible(true);
                game.requestFocusInWindow();
            }
        });
    }
}
