package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Refugio subterráneo. El frente (norte, z = 0) es la explanada; una puerta redonda da al vestíbulo y desde ahí se baja a seis plantas:
 * vivienda, técnica y, debajo, cuatro niveles de pasillos en rejilla (residencial, producción, laboratorio y sector reservado) con ocho salas cada uno.
 * La puerta es de verdad: la recoge un pistón mecánico de Create que mueve una manivela por cada lado.
 */
public final class Bunker {
    public static final int SX = 49, SY = 62, SZ = 60, CX = 24, CZ = 3;
    /** Capas de suelo: entrada, planta de vivienda y planta técnica. */
    public static final int G = 49, A = 41, T = 34;
    /** Suelos de los cuatro niveles hondos, de arriba abajo. */
    public static final int[] DEEP = {26, 18, 10, 2};
    /** Plano de la puerta, altura de su centro sobre G y bloques que se corre. */
    public static final int DOOR = 8, HUB = 4, SLIDE = 7;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String IRON = "create:industrial_iron_block|iron_block", SHEET = "createdeco:industrial_iron_sheet_metal|light_gray_terracotta", BARS = "createdeco:industrial_iron_bars|iron_bars", HULL = "createdeco:industrial_iron_hull|iron_block";
    private static final String TILE = "polished_andesite*6,smooth_stone*3,cobblestone", PLATE = "smooth_stone*5,light_gray_concrete*2,gravel";

    private final Vox v = new Vox(SX, SY, SZ, G);
    private final Rand r;
    private final Rooms m;
    private final int num;

    private Bunker(Rand r) { this.r = r; num = r.i(12, 98); m = new Rooms(v, r); m.wood = "spruce"; m.color = "blue"; m.mess = .5; }

    /** vent = columna del respiradero en el plano. */
    public static Vox make(Rand r, int[] vent) {
        Bunker b = new Bunker(r);
        b.shell();
        b.entrance();
        b.hall();
        b.living();
        b.works();
        b.stairs();
        b.deep();
        b.vent(vent[0], vent[1]);
        b.guard();
        b.decay();
        Finish.connect(b.v);
        return b.v;
    }

    /** ¿Es (dx,dy) parte de la puerta? Un disco de siete bloques con ocho dientes. */
    public static boolean gear(int dx, int dy) { int x = Math.abs(dx), y = Math.abs(dy); return x * x + y * y <= 13 || x == 4 && y == 0 || x == 0 && y == 4 || x == 3 && y == 3; }

    /* ---------- piezas ---------- */

    private void shell() {
        B.Mix c = B.mix("gray_concrete*6,light_gray_concrete");
        v.fill(2, 0, 9, 46, T - 2, SZ - 1, c, 1);       // los niveles hondos
        v.fill(2, T - 2, 22, 46, A + 7, 58, c, 1);    // las dos plantas
        v.fill(27, T - 2, 11, 45, T + 7, 22, c, 1);   // cámara del fondo
        v.fill(20, T - 2, 11, 28, T + 7, 22, c, 1);   // escalera a los niveles hondos
        v.fill(10, 15, 7, 44, G + 9, 19, c, 1);       // vestíbulo, puerta y su hueco
        v.fill(20, A - 1, 19, 28, G + 8, 27, c, 1);       // escalera
    }

    /** Vacía una sala y viste sus paredes: zócalo de chapa, franja de color y pilares. */
    private void room(int x0, int z0, int x1, int z1, int f, int h, String floor, String stripe) {
        v.fill(x0, f, z0, x1, f, z1, B.mix(floor), r.next());
        v.fill(x0, f + 1, z0, x1, f + h, z1, B.AIR);
        v.fill(x0, f + h + 1, z0, x1, f + h + 1, z1, "smooth_stone");
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) {
            boolean ex = x < x0 || x > x1, ez = z < z0 || z > z1;
            if (!ex && !ez) continue;
            boolean post = ex && ez || (ex ? (z - z0) % 6 == 5 : (x - x0) % 6 == 5);
            for (int k = 1; k <= h; k++) v.set(x, f + k, z, post ? IRON : k == 1 ? SHEET : k == 2 ? stripe : Rand.at(num, x, k, z) < .1 ? "light_gray_terracotta" : "light_gray_concrete");
        }
    }

    private void lamp(int x, int y, int z, double on) {
        if (!v.empty(x, y, z)) return;
        String c = r.chance(.2) ? "red" : "yellow";
        v.set(x, y, z, "createdeco:" + c + "_industrial_iron_lamp[facing=down,lit=" + r.chance(on) + "]|lantern[hanging=true]");
    }

    private void lamps(int x0, int z0, int x1, int z1, int y, int step, double on) { for (int x = x0; x <= x1; x += step) for (int z = z0; z <= z1; z += step) lamp(x, y, z, on); }

    /** Tubería por el techo: tramos finos de cobre con juntas. */
    private void pipe(int x, int y, int z0, int z1) {
        for (int z = z0; z <= z1; z++) if (v.empty(x, y, z)) v.set(x, y, z, z % 5 == 0 ? "create:copper_casing|waxed_copper_block" : r.chance(.06) ? "air" : "lightning_rod[facing=south]");
    }

    private void open(int x0, int y0, int z0, int x1, int y1, int z1) {
        v.fill(x0, y0, z0, x1, y1, z1, B.AIR);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) m.keepOpen(x, z);
    }

    private void sign(int x, int y, int z, Direction f, String color, String... l) {
        if (!v.empty(x, y, z)) return;
        v.set(x, y, z, B.f("spruce_wall_sign", f));
        v.tag(x, y, z, Arch.signTag(color, false, l));
    }

    private void decal(int x, int y, int z, String kind, Direction f) { if (v.empty(x, y, z)) v.set(x, y, z, B.f("createdeco:decal_" + kind + "[face=wall]|air", f)); }

    /** Atril con un libro escrito. */
    private void book(int x, int y, int z, Direction f, String title, String author, String... pages) {
        v.set(x, y, z, B.set(B.f("lectern[has_book=true]", f), "has_book", "true"));
        CompoundTag t = new CompoundTag(), b = new CompoundTag(), c = new CompoundTag(), w = new CompoundTag(), n = new CompoundTag();
        ListTag l = new ListTag();
        for (String p : pages) { CompoundTag q = new CompoundTag(); q.putString("raw", "\"" + p.replace("\n", "\\n") + "\""); l.add(q); }
        n.putString("raw", title);
        w.put("title", n); w.putString("author", author); w.put("pages", l);
        c.put("minecraft:written_book_content", w);
        b.putString("id", "minecraft:written_book"); b.putInt("count", 1); b.put("components", c);
        t.putString("id", "minecraft:lectern"); t.put("Book", b); t.putInt("Page", 0);
        v.tag(x, y, z, t);
    }

    /** Vecino del refugio que no llegó a salir: mono azul y casco a veces. */
    private void dweller(int x, int y, int z) {
        if (!v.empty(x, y, z) || !v.empty(x, y + 1, z)) return;
        CompoundTag e = new CompoundTag();
        e.putString("id", "minecraft:zombie"); e.putBoolean("PersistenceRequired", true);
        ListTag armor = new ListTag(), tags = new ListTag();
        for (String p : new String[]{"leather_boots", "leather_leggings", "leather_chestplate", null}) {
            CompoundTag i = new CompoundTag(), c = new CompoundTag(), d = new CompoundTag();
            if (p != null) { d.put("rgb", IntTag.valueOf(p.endsWith("boots") ? 0x3A3A3A : 0x1F4FA0)); c.put("minecraft:dyed_color", d); i.putString("id", "minecraft:" + p); i.putInt("count", 1); i.put("components", c); }
            else if (r.chance(.3)) { i.putString("id", "minecraft:iron_helmet"); i.putInt("count", 1); }
            armor.add(i);
        }
        e.put("ArmorItems", armor);
        tags.add(StringTag.valueOf("fallencities")); e.put("Tags", tags);
        v.ents.add(new Vox.Ent(x + .5, y, z + .5, e));
    }

    /* ---------- entrada ---------- */

    private void entrance() {
        // explanada y fachada
        v.fill(CX - 14, G, 0, CX + 14, G, 6, B.mix("gray_concrete*6,gravel,cracked_stone_bricks,gravel"), r.next());
        v.fill(CX - 13, G + 1, 0, CX + 13, G + 12, 6, B.AIR);
        v.fill(CX - 14, G + 10, 7, CX + 14, G + 12, 10, B.AIR);
        v.fill(CX - 14, G - 2, 7, CX + 14, G + 9, 7, B.mix("light_gray_concrete*7,gray_concrete*2,light_gray_terracotta,cracked_stone_bricks"), r.next());
        v.fill(CX - 14, G + 9, 7, CX + 14, G + 9, 7, "gray_concrete");
        for (int x = -14; x <= 14; x += 7) if (x != 0) v.fill(CX + x, G + 1, 7, CX + x, G + 9, 7, IRON);
        for (int x = -13; x <= 13; x++) v.set(CX + x, G, 5, Math.floorMod(x, 4) < 2 ? "yellow_concrete" : "black_concrete");
        // marco: aro de metal con franjas de peligro alrededor del hueco redondo
        for (int dx = -5; dx <= 5; dx++) for (int dy = -HUB + 1; dy <= 5; dy++) {
            double d = Math.hypot(dx, dy);
            if (d > 5.6) continue;
            v.set(CX + dx, G + HUB + dy, 7, d > 4.5 ? Math.floorMod(dx + dy, 4) < 2 ? "yellow_concrete" : "black_concrete" : IRON);
        }
        // hueco del disco, sitio para recogerlo y carril del pistón
        for (int dx = -4; dx <= 4; dx++) for (int dy = -4; dy <= 4; dy++) for (int s = 0; s <= SLIDE; s++) if (gear(dx, dy)) v.set(CX + dx + s, G + HUB + dy, DOOR, B.AIR);
        int py = G + HUB - 2;
        v.fill(CX + 4, py, DOOR, CX + 18, py, DOOR, B.AIR);
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) { if (Math.abs(dx) + Math.abs(dy) == 4) continue; v.set(CX + dx, G + HUB + dy, 7, B.AIR); v.set(CX + dx, G + HUB + dy, 9, B.AIR); }
        for (int dx = -4; dx <= 4; dx++) for (int dy = -4; dy <= 4; dy++) if (gear(dx, dy)) {
            double d = Math.hypot(dx, dy);
            v.set(CX + dx, G + HUB + dy, DOOR, d > 3.9 || d > 2.9 && (dx == 0 || dy == 0) ? "create:brass_casing|gold_block" : d > 2.9 ? IRON : d < .5 ? "create:brass_casing|gold_block" : d < 1.6 ? HULL.replace("|", "[facing=north]|") : SHEET);
        }
        v.set(CX + 4, py, DOOR, "create:mechanical_piston_head[facing=west,type=sticky]|iron_block");
        for (int k = 5; k <= 10; k++) v.set(CX + k, py, DOOR, "create:piston_extension_pole[facing=west]|iron_bars");
        v.set(CX + 11, py, DOOR, "create:sticky_mechanical_piston[facing=west,state=extended,axis_along_first=false]|iron_block");
        CompoundTag piston = new CompoundTag(); // sin esto Create cree que está recogido y recorta su velocidad a cero
        piston.putString("id", "create:mechanical_piston"); piston.putFloat("Offset", SLIDE); piston.putInt("ExtensionLength", SLIDE);
        v.tag(CX + 11, py, DOOR, piston);
        for (int s = -1; s <= 1; s += 2) {
            v.set(CX + 11, py, DOOR + s, "create:shaft[axis=z]|iron_block");
            v.set(CX + 11, py, DOOR + 2 * s, B.f("create:hand_crank|air", s < 0 ? N : S));
        }
        sign(CX + 12, py, 6, N, "black", "MANIVELA", "mantener pulsada", "de pie: abre", "agachado: cierra");
        // peldaños del umbral
        for (int dx = -1; dx <= 1; dx++) v.set(CX + dx, G + 1, 6, "polished_andesite_stairs[facing=south]");
        // número del refugio, grande, a la izquierda
        digit(CX - 9, num % 10); digit(CX - 13, num / 10);
        sign(CX + 9, G + 5, 6, N, "black", "REFUGIO " + num, "Aforo: 120", "COMPLETO", "");
        decal(CX + 8, G + 6, 6, "radioactive", N); decal(CX + 6, G + 8, 6, "warning", N); decal(CX - 6, G + 8, 6, "no_entry", N);
        for (int x = -10; x <= 10; x += 5) if (x != 0) v.set(CX + x, G + 9, 6, "createdeco:red_industrial_iron_lamp[facing=north,lit=" + r.chance(.7) + "]|redstone_lamp");
        // parapetos y restos de los que llegaron tarde
        for (int s = -1; s <= 1; s += 2) for (int z = 0; z < 7; z++) { v.set(CX + 13 * s, G + 1, z, "gray_concrete"); if (z > 4) v.set(CX + 13 * s, G + 2, z, "gray_concrete"); }
        for (int k = 0; k < 7; k++) { int x = CX + r.i(-8, 8), z = r.i(0, 4); if (v.empty(x, G + 1, z)) v.set(x, G + 1, z, r.pick("skeleton_skull[rotation=" + r.i(16) + "]", "brown_carpet", "cobblestone_slab", "campfire[lit=false]", "stone_button[face=floor]")); }
        m.loot(CX - 9, G + 1, 5, "trash", Direction.UP);
        sign(CX - 9, G + 2, 6, N, "red", "DIJERON", "QUE HABIA", "SITIO");
    }

    private static final int[][] ROWS = {{7, 5, 5, 5, 7}, {2, 6, 2, 2, 7}, {7, 1, 7, 4, 7}, {7, 1, 7, 1, 7}, {5, 5, 7, 1, 1}, {7, 4, 7, 1, 7}, {7, 4, 7, 5, 7}, {7, 1, 1, 1, 1}, {7, 5, 7, 5, 7}, {7, 5, 7, 1, 7}};

    /** Cifra de 3x5 pintada en la fachada; quien mira al sur ve la x crecer hacia su izquierda. */
    private void digit(int x, int d) {
        for (int y = 0; y < 5; y++) for (int k = 0; k < 3; k++) if ((ROWS[d][y] >> k & 1) != 0) v.set(x + 2 - k, G + 7 - y, 7, r.chance(.08) ? "yellow_terracotta" : "yellow_concrete");
    }

    private void hall() {
        int x0 = CX - 7, x1 = CX + 12, z0 = 10, z1 = 18;
        // la pared interior del hueco se queda como está: solo se viste lo demás
        Vox door = new Vox(SX, 12, 1, 0);
        for (int x = 0; x < SX; x++) for (int y = 0; y < 12; y++) door.set(x, y, 0, v.get(x, G + y, 9));
        room(x0, z0, x1, z1, G, 6, TILE, "yellow_concrete");
        for (int x = CX - 5; x <= CX + 5; x++) for (int y = 1; y < 8; y++) { BlockState s = door.get(x, y, 0); v.set(x, G + y, 9, s != null && s.isAir() ? s : B.s(IRON)); }
        int py = G + HUB - 2;
        v.set(CX + 11, py, 9, "create:shaft[axis=z]|iron_block"); v.set(CX + 11, py, 10, B.f("create:hand_crank|air", S));
        sign(CX + 10, py, 10, S, "black", "MANIVELA", "agachado: abre", "de pie: cierra", "");
        for (int dx = -1; dx <= 1; dx++) v.set(CX + dx, G + 1, 10, "polished_andesite_stairs[facing=north]");
        // arcos de descontaminación
        for (int z = 13; z <= 15; z += 2) { v.fill(CX - 3, G + 1, z, CX - 3, G + 4, z, SHEET); v.fill(CX + 3, G + 1, z, CX + 3, G + 4, z, SHEET); v.fill(CX - 3, G + 5, z, CX + 3, G + 5, z, SHEET); for (int x = -1; x <= 1; x++) v.set(CX + x, G + 4, z, x == 0 ? "create:nozzle[facing=down]|iron_trapdoor" : "lightning_rod[facing=down]"); }
        for (int x = CX - 2; x <= CX + 2; x++) for (int z = 12; z <= 16; z++) v.set(x, G, z, "createdeco:industrial_iron_catwalk|smooth_stone");
        v.fill(CX - 2, G - 1, 12, CX + 2, G - 1, 16, "gray_concrete");
        // taquillas y bancos
        for (int z = 11; z <= 17; z++) { v.set(x1, G + 1, z, "createdeco:industrial_iron_trapdoor[open=true,facing=west]|iron_trapdoor[open=true,facing=west]"); v.set(x1, G + 2, z, "createdeco:industrial_iron_trapdoor[open=true,facing=west]|iron_trapdoor[open=true,facing=west]"); }
        m.loot(x1, G + 1, 14, "bunker", W); v.set(x1, G + 2, 14, "iron_block");
        for (int z = 12; z <= 16; z++) v.set(x1 - 3, G + 1, z, "another_furniture:spruce_bench|spruce_stairs[facing=west]");
        // puesto de guardia, con el interruptor de la defensa
        v.fill(x0 + 3, G + 1, 14, x0 + 3, G + 5, 18, "light_gray_concrete"); v.fill(x0, G + 1, 14, x0 + 3, G + 5, 14, "light_gray_concrete");
        v.fill(x0 + 3, G + 2, 15, x0 + 3, G + 3, 17, "glass"); v.set(x0 + 1, G + 1, 14, B.AIR); v.set(x0 + 1, G + 2, 14, B.AIR); m.keepOpen(x0 + 1, 14);
        v.set(x0 + 2, G + 1, 17, "smooth_stone"); v.set(x0 + 2, G + 2, 17, "create:content_observer|observer"); v.set(x0 + 1, G + 1, 17, B.f("another_furniture:spruce_chair|spruce_stairs", E));
        // palanca en un bloque de la pared: lo alimenta, y el enlace de encima avisa a las torretas
        v.set(x0, G + 1, 18, IRON); v.set(x0, G + 2, 18, IRON);
        v.set(x0, G + 2, 17, "lever[face=wall,facing=north,powered=false]");
        v.set(x0, G + 3, 18, "create:redstone_link[facing=up,receiver=false,powered=false]|air"); v.tag(x0, G + 3, 18, link(true));
        sign(x0 + 1, G + 3, 18, N, "red", "DEFENSA EXTERIOR", "palanca abajo:", "torretas paradas", "");
        lamps(x0 + 2, 12, x1 - 1, 17, G + 6, 5, .8);
        decal(CX - 6, G + 4, 10, "fire", S);
        dweller(CX + 6, G + 1, 15);
    }

    private static CompoundTag link(boolean send) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "create:redstone_link");
        t.putBoolean("Transmitter", send);
        for (String k : new String[]{"FrequencyFirst", "FrequencyLast"}) { CompoundTag i = new CompoundTag(); i.putString("id", k.endsWith("First") ? "minecraft:iron_door" : "minecraft:target"); i.putInt("count", 1); t.put(k, i); }
        return t;
    }

    /* ---------- defensa ---------- */

    /** Torretas de Scorched Guns con munición contada; sin el mod, dos dispensadores en el umbral. */
    private void guard() {
        if (B.exists("scguns:auto_turret") && B.exists("scguns:player_turret_targeting_module")) {
            for (int s = -1; s <= 1; s += 2) {
                int x = CX + 12 * s;
                v.fill(x - 1, G + 1, 1, x + 1, G + 2, 3, "gray_concrete"); v.fill(x - 1, G + 2, 1, x + 1, G + 2, 1, "yellow_concrete");
                turret(x, G + 3, 2, "auto_turret", "compact_copper_round", 40);
                turret(CX + 9 * s, G + 10, 8, "basic_turret", "standard_copper_round", 28);
            }
            return;
        }
        for (int s = -1; s <= 1; s += 2) {
            int x = CX + 3 * s;
            v.set(x, G + 1, 6, B.f("dispenser", s < 0 ? E : W));
            CompoundTag t = new CompoundTag(), i = new CompoundTag();
            ListTag l = new ListTag();
            i.putByte("Slot", (byte) 0); i.putString("id", "minecraft:arrow"); i.putInt("count", 12); l.add(i);
            t.putString("id", "minecraft:dispenser"); t.put("Items", l);
            v.tag(x, G + 1, 6, t);
            v.set(CX + 2 * s, G + 1, 6, "stone_pressure_plate");
        }
    }

    /** El receptor de debajo alimenta el bloque que la sostiene cuando se baja la palanca, y con señal la torreta se detiene. */
    private void turret(int x, int y, int z, String kind, String ammo, int n) {
        v.set(x, y - 1, z, IRON);
        v.set(x, y - 2, z, "create:redstone_link[facing=down,receiver=true,powered=false]"); v.tag(x, y - 2, z, link(false));
        v.set(x, y, z, "scguns:" + kind + "[facing=north,powered=false]");
        CompoundTag t = new CompoundTag(), inv = new CompoundTag(), i = new CompoundTag();
        ListTag l = new ListTag();
        i.putInt("Slot", 0); i.putString("id", "scguns:" + ammo); i.putInt("count", n); l.add(i);
        inv.putInt("Size", 10); inv.put("Items", l);
        t.putString("id", "scguns:" + kind); t.put("Inventory", inv);
        v.tag(x, y, z, t);
        v.set(x, y, z + 1, "scguns:player_turret_targeting_module[facing=south,connected=true]");
    }

    /* ---------- planta de vivienda ---------- */

    private void corridor(int f, int z0, int z1) {
        room(CX - 2, z0, CX + 2, z1, f, 5, "polished_andesite*5,smooth_stone*2,gravel", "yellow_concrete");
    }

    private void doors(int f) {
        for (int z : new int[]{28, 39, 46}) for (int x = CX - 3; x <= CX + 3; x += 6) open(x, f + 1, z, x, f + 3, z + 1);
    }

    private void living() {
        int y = A + 1;
        corridor(A, 24, 56);
        room(4, 24, 20, 33, A, 5, "spruce_planks*5,stripped_spruce_wood", "blue_concrete");
        room(28, 24, 44, 33, A, 5, "white_concrete*2,light_blue_terracotta", "orange_concrete");
        room(4, 35, 20, 44, A, 5, "smooth_quartz*5,white_concrete", "red_concrete");
        room(28, 35, 44, 44, A, 5, TILE, "blue_concrete");
        room(4, 46, 20, 56, A, 5, "smooth_stone", "lime_concrete");
        room(28, 46, 44, 56, A, 5, PLATE, "brown_concrete");
        doors(A);
        // dormitorios: literas en dos filas
        for (int x = 9; x <= 18; x += 3) for (int z = 24; z <= 32; z += 7) {
            Direction h = z == 24 ? N : S;
            int hz = z == 24 ? 24 : 33;
            for (int k = 0; k < 2; k++) { int b = y + k * 2; if (k == 1) { v.fill(x, b - 1, Math.min(hz, hz - h.getStepZ()), x, b - 1, Math.max(hz, hz - h.getStepZ()), "spruce_slab[type=top]"); } m.bed(x, b, hz, h); }
            v.fill(x + 1, y, hz, x + 1, y + 2, hz, "spruce_fence");
        }
        m.loot(4, y, 33, "bunker", E); m.loot(20, y, 24, "home", W); m.loot(11, y, 24, "home", Direction.UP);
        sign(20, y + 1, 26, W, "black", "Luces fuera", "a las 22:00", "", "- Supervision");
        dweller(12, y, 28); dweller(16, y, 29); m.spawner(5, y, 29, Mobs.Kind.WALKERS);
        // comedor y cocina
        for (int z = 26; z <= 31; z += 5) for (int x = 31; x <= 39; x++) { if (x == 35) continue; m.table(x, y, z); if (r.chance(.8)) m.chair(x, y, z - 1, S); if (r.chance(.8)) m.chair(x, y, z + 1, N); if (r.chance(.25)) m.onTable(x, y + 1, z); }
        for (int z = 24; z <= 33; z++) { v.set(44, y, z, z % 3 == 0 ? "smoker[facing=west]" : z % 3 == 1 ? "smooth_quartz" : "cauldron"); if (z % 3 == 1) v.set(44, y + 2, z, "barrel[facing=west]"); }
        m.loot(44, y, 25, "food", W); m.loot(44, y, 31, "bunker", W); m.loot(28, y, 33, "kitchen", E);
        v.set(41, y, 28, "create:blaze_burner[blaze=none]|furnace"); v.set(41, y + 1, 28, "create:basin|cauldron"); v.set(41, y + 3, 28, "create:mechanical_mixer|iron_block");
        sign(43, y + 3, 24, S, "black", "HOY:", "crema de algas", "MANANA:", "crema de algas");
        dweller(35, y, 28);
        // enfermería
        for (int x = 7; x <= 19; x += 4) { m.color = "white"; m.bed(x, y, 44, S); m.color = "blue"; v.fill(x + 2, y, 43, x + 2, y + 1, 44, "white_stained_glass_pane"); }
        m.furnish("surgery", 5, 35, 13, 41, y, 5);
        m.loot(4, y, 35, "hospital", E); m.loot(4, y, 44, "bunker", E); v.set(4, y, 38, "smooth_quartz"); v.set(4, y + 1, 38, "brewing_stand");
        book(17, y, 36, S, "Parte medico", "Dra. Ibarra", "Dia 97. Tercer caso esta semana.\n\nTodos trabajaban con el agua de la planta tecnica. Ninguno ha salido al exterior. Nadie HA PODIDO salir.", "Dia 101. El supervisor quiere que escriba 'gripe'.\n\nEl de la cama 2 ya no respira. Pero se mueve.", "Dia 102. Cierro la puerta por dentro.");
        dweller(8, y, 42); dweller(14, y, 38);
        // sala común: juegos, música y clase
        for (int z = 36; z <= 43; z += 3) { m.sofa(29, y, z, E); m.table(31, y, z); }
        v.set(28, y, 44, "jukebox"); v.set(44, y, 35, "note_block"); v.set(43, y, 35, "another_furniture:spruce_tall_stool|spruce_fence");
        v.fill(37, y, 39, 40, y, 41, "green_wool"); for (int x = 36; x <= 41; x += 5) for (int z = 39; z <= 41; z++) v.set(x, y, z, "spruce_slab[type=bottom]"); // billar
        for (int z = 36; z <= 43; z++) for (int k = 0; k < 3; k++) if (r.chance(.8)) v.set(44, y + k, z, "bookshelf");
        m.loot(44, y, 40, "library", W); v.set(44, y + 1, 40, B.AIR);
        v.set(32, y + 2, 35, "blue_wall_banner[facing=south]"); v.set(38, y + 2, 35, "yellow_wall_banner[facing=south]");
        sign(35, y + 2, 35, S, "black", "JUNTOS", "AQUI ABAJO", "ES MEJOR", "");
        book(34, y, 43, N, "Normas del refugio " + num, "Supervision", "1. Fuera no queda nada.\n2. La puerta no se toca.\n3. El agua es segura.\n4. Quien pregunte, trabaja el doble.", "5. Si suena la sirena, todos a su cuarto.\n6. Si NO suena, tambien.");
        // invernadero
        for (int x = 5; x <= 19; x += 1) for (int z = 47; z <= 55; z++) {
            int c = (x - 5) % 5;
            if (c == 4 || z == 51) continue;
            v.set(x, A, z, c == 2 && z % 4 == 1 ? "water" : "farmland[moisture=7]");
            if (v.get(x, A, z).getFluidState().isEmpty()) { String[] p = {"wheat[age=" + r.i(4, 7) + "]", "carrots[age=" + r.i(3, 7) + "]", "potatoes[age=" + r.i(4, 7) + "]"}; v.set(x, y, z, r.chance(.8) ? p[(x - 5) / 5 % 3] : "air"); }
        }
        for (int x = 7; x <= 18; x += 5) for (int z = 48; z <= 54; z += 3) { v.set(x, y + 4, z, "ochre_froglight"); v.set(x - 1, y + 4, z, "purple_stained_glass_pane"); v.set(x + 1, y + 4, z, "purple_stained_glass_pane"); }
        for (int k = 0; k < 40; k++) { int x = r.i(4, 20), z = r.i(46, 56), h = r.i(1, 3); if (!v.empty(x, y + 4, z)) continue; for (int q = 0; q < h; q++) v.set(x, y + 4 - q, z, "cave_vines" + (q < h - 1 ? "_plant" : "") + "[berries=" + r.chance(.4) + "]"); }
        m.loot(4, y, 56, "farm", E); v.set(4, y, 46, "composter[level=5]"); v.set(5, y, 46, "bee_nest");
        // almacén: estanterías
        for (int x = 31; x <= 42; x += 4) for (int z = 48; z <= 54; z++) for (int k = 0; k < 4; k++) { if (z == 51) continue; double q = r.d(); v.set(x, y + k, z, k % 2 == 1 ? "spruce_slab[type=top]" : q < .5 ? "create:cardboard_block|barrel" : q < .62 ? "create:item_vault[axis=z]|barrel" : q < .75 ? "barrel[facing=east]" : "air"); if (k == 0 && q > .93) m.loot(x, y, z, "bunker", E); }
        m.loot(44, y, 56, "storage", W); m.loot(44, y, 46, "bunker", W); m.loot(28, y, 56, "food", E);
        dweller(33, y, 51);
        for (int[] c : new int[][]{{7, 27}, {17, 31}, {31, 28}, {41, 31}, {7, 38}, {17, 42}, {31, 40}, {42, 38}, {33, 50}, {41, 53}}) lamp(c[0], y + 4, c[1], .7);
        for (int z = 29; z <= 48; z += 6) lamp(CX, y + 4, z, .7);
        pipe(CX - 2, y + 4, 27, 56); pipe(CX + 2, y + 4, 27, 56); pipe(CX - 1, y + 4, 27, 48);
        sign(CX - 2, y + 2, 30, E, "black", "<-- DORMITORIOS", "COMEDOR -->"); sign(CX - 2, y + 2, 41, E, "black", "<-- ENFERMERIA", "SALA COMUN -->"); sign(CX - 2, y + 2, 45, E, "black", "<-- INVERNADERO", "ALMACEN -->", "PLANTA TECNICA", "al fondo, abajo");
        dweller(CX, y, 36);
    }

    /* ---------- planta técnica ---------- */

    private void works() {
        int y = T + 1;
        corridor(T, 24, 48);
        room(4, 46, 20, 56, T, 5, PLATE, "orange_concrete");
        room(28, 46, 44, 56, T, 5, PLATE, "yellow_concrete");
        room(4, 35, 20, 44, T, 5, TILE, "blue_concrete");
        room(28, 35, 44, 44, T, 5, "smooth_stone", "red_concrete");
        room(4, 24, 20, 33, T, 5, "smooth_stone*4,mud", "light_blue_concrete");
        room(28, 24, 44, 33, T, 5, "dark_oak_planks*4,stripped_dark_oak_wood", "green_concrete");
        room(29, 13, 43, 21, T, 5, "polished_deepslate", "yellow_concrete");
        doors(T);
        // generador: caldera, máquinas de vapor y volantes
        for (int q = 0; q < 2; q++) {
            int bx = 13, bz = 47 + q * 6;
            for (int k = 0; k < 3; k++) for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) v.set(bx + a, y + 1 + k, bz + b, "create:fluid_tank[bottom=" + (k == 0) + ",top=" + (k == 2) + ",shape=" + (a == 1 || b == 1 ? "window" : "plain") + "]|iron_block");
            for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) v.set(bx + a, y, bz + b, "create:blaze_burner[blaze=none]|magma_block");
            v.set(bx - 1, y + 2, bz + 1, "create:steam_engine[face=wall,facing=west]|iron_bars");
            for (int b = -1; b <= 3; b++) if (v.empty(bx - 3, y + 2, bz + b)) v.set(bx - 3, y + 2, bz + b, b == 3 ? "create:flywheel[axis=z]|iron_bars" : "create:shaft[axis=z]|iron_bars");
            v.set(bx - 3, y + 1, bz, Energy.CASING); v.set(bx - 3, y, bz, Energy.WINDING);
            Energy.device(v, bx - 3, y + 2, bz - 1, "powergrid:voltage_gauge", N, "lever[face=floor]");
        }
        v.set(4, y, 46, "create:stressometer[facing=east]|observer"); m.loot(4, y, 56, "industrial", E); m.loot(4, y, 50, "bunker", E);
        sign(4, y + 2, 52, E, "red", "CALDERA 2", "sin agua desde", "el dia 98");
        m.spawner(6, y, 53, Mobs.Kind.SEWER);
        // taller de Create
        m.furnish("workshop", 28, 46, 44, 56, y, 5); m.loot(44, y, 56, "workshop", W); m.loot(44, y, 46, "bunker", W);
        for (int x = 34; x <= 38; x++) { v.set(x, y, 51, "create:depot|smooth_stone_slab"); if (x % 2 == 0) v.set(x, y + 2, 51, "create:mechanical_press[facing=north]|piston"); }
        dweller(32, y, 50);
        // sala de control
        for (int x = 6; x <= 18; x += 1) { if (x == 12) continue; v.set(x, y, 36, r.pick("create:andesite_casing|smooth_stone", HULL, "create:brass_casing|smooth_stone")); v.set(x, y + 1, 35, x % 3 == 0 ? "redstone_lamp[lit=true]" : "black_stained_glass"); v.set(x, y + 2, 35, x % 4 == 1 ? "lime_stained_glass" : "black_stained_glass"); if (x % 3 == 0) m.chair(x, y, 37, N); }
        for (int x = 6; x <= 18; x += 4) v.set(x, y + 1, 36, r.pick("lever[face=floor]", "stone_button[face=floor]", "create:desk_bell[facing=up]|stone_button[face=floor]", "daylight_detector"));
        for (int z = 40; z <= 43; z += 3) for (int x = 6; x <= 17; x++) if (x % 5 != 0) { v.set(x, y, z, r.pick("create:andesite_casing|iron_block", "createdeco:industrial_iron_hull|iron_block", "observer")); v.set(x, y + 1, z, r.pick("create:railway_casing|iron_block", "redstone_lamp", "observer")); }
        book(12, y, 37, N, "Registro de la puerta", "Turno de noche", "Dia 211. El contador exterior marca CERO. Lleva meses en cero.\n\nEl supervisor dice que esta roto. Lo cambie ayer por el nuevo. Cero.", "Dia 212. No esta roto.\n\nHe bajado la palanca de las torretas. Que nadie dispare a los que vengan.", "Dia 213. Alguien la ha vuelto a subir.");
        m.loot(20, y, 44, "electronics", W); m.loot(4, y, 35, "bunker", E); dweller(12, y, 41);
        // armería, con reja
        v.fill(33, y, 35, 33, y + 4, 44, BARS); open(33, y, 39, 33, y + 1, 39); v.door(33, y, 39, "createdeco:industrial_iron_door|spruce_door", W, true, false);
        for (int z = 36; z <= 43; z += 2) { m.loot(44, y, z, z % 4 == 0 ? "bunker_armory" : "police", W); v.set(44, y + 1, z, "spruce_slab"); v.set(44, y, z + 1, "smithing_table"); }
        for (int x = 36; x <= 42; x += 3) { v.set(x, y, 35, "target"); v.set(x, y + 1, 35, "target"); }
        m.loot(38, y, 44, "bunker_armory", N); v.set(40, y, 44, "grindstone[face=floor]"); v.set(42, y, 44, "anvil[facing=east]");
        CompoundTag stand = new CompoundTag(); stand.putString("id", "minecraft:armor_stand"); v.ents.add(new Vox.Ent(36.5, y, 41.5, stand));
        sign(34, y + 2, 40, E, "red", "SOLO PERSONAL", "AUTORIZADO");
        m.spawner(30, y, 43, Mobs.Kind.SPECIAL);
        // depuradora: tanques y una balsa turbia
        for (int x = 6; x <= 11; x++) for (int z = 26; z <= 31; z++) { boolean rim = x == 6 || x == 11 || z == 26 || z == 31; v.set(x, y, z, rim ? "createdeco:industrial_iron_sheet_metal|smooth_stone" : "water"); }
        for (int z = 25; z <= 31; z += 3) for (int k = 0; k < 4; k++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) v.set(15 + a, y + k, z + b, "create:fluid_tank[bottom=" + (k == 0) + ",top=" + (k == 3) + ",shape=plain]|waxed_copper_block");
        v.set(13, y, 30, "create:mechanical_pump[facing=east]|piston"); v.set(12, y, 30, "create:fluid_pipe[east=true,west=true,north=false,south=false,up=false,down=false]|iron_bars"); v.set(14, y, 30, "create:fluid_pipe[east=true,west=true,north=false,south=false,up=false,down=false]|iron_bars");
        for (int k = 0; k < 9; k++) { int x = r.i(4, 14), z = r.i(24, 33); if (v.empty(x, y, z)) v.set(x, y, z, r.pick("brown_mushroom", "red_mushroom", "moss_carpet", "warped_fungus")); }
        sign(4, y + 2, 28, E, "lime", "NO BEBER", "", "(ya es tarde)"); m.loot(4, y, 33, "sewer", E); m.spawner(18, y, 32, Mobs.Kind.INFECTED_LAB);
        // despacho del supervisor
        for (int x = 34; x <= 38; x++) v.set(x, y, 28, "dark_oak_planks"); v.set(34, y, 27, "dark_oak_planks"); v.set(38, y, 27, "dark_oak_planks"); m.chair(36, y, 27, S);
        v.set(35, y + 1, 28, "another_furniture:green_lamp[facing=up,lit=true,base=true]|lantern"); v.set(37, y + 1, 28, "black_stained_glass_pane");
        for (int x = 34; x <= 38; x++) for (int z = 30; z <= 32; z++) v.set(x, y, z, "red_carpet");
        for (int z = 25; z <= 32; z++) for (int k = 0; k < 4; k++) v.set(44, y + k, z, "bookshelf");
        m.loot(44, y, 28, "office", W); m.loot(28, y, 33, "bunker", E); m.sofa(30, y, 33, N); v.set(28, y, 24, "dark_oak_fence"); v.set(28, y + 1, 24, "skeleton_skull");
        book(39, y, 28, N, "Ultima carta", "El supervisor", "La puerta se podia abrir desde el primer mes.\n\nFuera habia aire, sol y gente llamando. Los oia por el interfono.", "La Compania pago por saber cuanto aguanta un pueblo creyendo que esta solo.\n\nLo del agua no fue un accidente. Fue la segunda fase.", "Lo que nos pagaron sigue detras de mi despacho. La palanca esta entre los libros.\n\nQue lo aproveche alguien que no sea yo.");
        // cámara: tras la puerta de hierro que abre la palanca escondida junto a la librería
        v.fill(42, y, 22, 42, y + 2, 23, B.AIR); v.set(42, y + 2, 23, IRON); v.set(42, y + 2, 22, IRON);
        v.door(42, y, 23, "iron_door", S, false, false); m.keepOpen(42, 23);
        v.set(43, y + 1, 23, "dark_oak_planks"); v.set(43, y + 1, 24, "lever[face=wall,facing=south,powered=false]"); v.set(43, y + 2, 24, "bookshelf"); v.set(43, y + 3, 24, "bookshelf"); v.set(43, y, 24, "bookshelf"); v.set(44, y, 24, "bookshelf");
        for (int x = 31; x <= 41; x += 5) { v.fill(x, y, 16, x, y, 18, "create:brass_casing|gold_block"); m.loot(x, y + 1, 17, "bunker_vault", Direction.UP); }
        m.loot(29, y, 13, "bunker_vault", E); m.loot(43, y, 13, "bunker_armory", W); m.loot(36, y, 13, "bunker_vault", S);
        for (int x = 30; x <= 38; x += 4) { v.set(x, y, 21, IRON); v.set(x, y + 1, 21, r.pick("create:brass_block|gold_block", "raw_gold_block", "lapis_block", "copper_block")); }
        sign(36, y + 2, 13, S, "yellow", "SEGUNDA FASE", "pago recibido", "", "- La Compania");
        dweller(33, y, 19); dweller(39, y, 15); m.spawner(29, y, 21, Mobs.Kind.SPECIAL);
        for (int[] c : new int[][]{{8, 50}, {17, 51}, {31, 51}, {41, 51}, {8, 39}, {16, 39}, {31, 39}, {39, 39}, {9, 28}, {18, 28}, {32, 29}, {40, 30}, {33, 15}, {39, 19}}) lamp(c[0], y + 4, c[1], .6);
        for (int z = 27; z <= 46; z += 6) lamp(CX, y + 4, z, .5);
        pipe(CX - 2, y + 4, 24, 48); pipe(CX + 2, y + 4, 24, 48); pipe(CX + 1, y + 4, 24, 48);
        sign(CX + 2, y + 2, 45, W, "black", "GENERADOR -->", "<-- TALLER"); sign(CX + 2, y + 2, 41, W, "black", "CONTROL -->", "<-- ARMERIA"); sign(CX + 2, y + 2, 30, W, "black", "AGUA -->", "<-- SUPERVISION");
        sign(CX, y + 2, 24, S, "red", "NOS MINTIERON", "FUERA HAY SOL");
        dweller(CX, y, 28); dweller(CX + 1, y, 42);
        v.set(CX - 1, y, 24, "skeleton_skull[rotation=9]");
    }

    /* ---------- unir plantas ---------- */

    private void stairs() {
        for (int i = 0; i < 8; i++) { // del vestíbulo a la vivienda
            int z = 19 + i, y = G - i;
            v.fill(CX - 1, y + 1, z, CX + 1, y + 4, z, B.AIR);
            v.fill(CX - 1, y, z, CX + 1, y, z, "polished_andesite_stairs[facing=north]");
            if (i % 3 == 1) v.set(CX - 2, y + 2, z, "createdeco:yellow_industrial_iron_lamp[facing=east,lit=true]|redstone_lamp");
        }
        v.fill(CX - 1, A + 1, 27, CX + 1, A + 4, 27, B.AIR);
        for (int z = 24; z <= 26; z++) for (int x : new int[]{CX - 2, CX + 2}) v.fill(x, A + 1, z, x, A + 5, z, "light_gray_concrete");
        for (int i = 0; i < 7; i++) { // y de ahí a la técnica
            int z = 55 - i, y = A - i;
            v.fill(CX - 1, y + 1, z, CX + 1, Math.max(y + 4, A), z, B.AIR);
            v.fill(CX - 1, y, z, CX + 1, y, z, "polished_andesite_stairs[facing=south]");
        }
        v.fill(CX - 1, T + 1, 48, CX + 1, T + 4, 48, B.AIR);
        for (int x = CX - 1; x <= CX + 1; x++) v.set(x, A + 1, 48, BARS);
        for (int z = 49; z <= 54; z++) for (int x : new int[]{CX - 1, CX + 1}) for (int k = T + 1; k <= A - 1; k++) if (v.get(x + (x < CX ? -1 : 1), k, z) == null) v.set(x + (x < CX ? -1 : 1), k, z, "light_gray_concrete");
    }

    /* ---------- niveles hondos ---------- */

    /** Primera z de cada fila de salas (ocho bloques de fondo) y primera x de cada columna (doce de ancho). */
    private static final int[] ROWZ = {15, 24, 37, 46}, COLX = {9, 28};

    /** Sala de un nivel hondo: tipo de mueble, botín seguro, suelo, franja y cartel. */
    private record Den(String kind, String loot, String floor, String stripe, String name) {}

    private static final Den[][] DENS = {
            { // residencial
                new Den("bedroom", "home", "spruce_planks*5,stripped_spruce_wood", "blue_concrete", "FAMILIAS A"), new Den("class", "school", "birch_planks*4,oak_planks", "green_concrete", "ESCUELA"),
                new Den("living", "home", "oak_planks*3,spruce_planks", "orange_concrete", "SALA DE ESTAR"), new Den("library", "library", "dark_oak_planks*4,stripped_dark_oak_wood", "brown_concrete", "BIBLIOTECA"),
                new Den("bath", "medicine", "smooth_quartz*4,light_blue_terracotta", "light_blue_concrete", "DUCHAS"), new Den("chapel", "bunker", "stone_bricks*3,cracked_stone_bricks", "purple_concrete", "CAPILLA"),
                new Den("bedroom", "home", "spruce_planks*5,stripped_spruce_wood", "blue_concrete", "FAMILIAS B"), new Den("gym", "storage", "polished_andesite*3,smooth_stone", "red_concrete", "GIMNASIO")},
            { // producción
                new Den("mushrooms", "farm", "mycelium*3,podzol,rooted_dirt", "lime_concrete", "SETAS"), new Den("kitchen", "food", "polished_andesite*3,white_concrete", "orange_concrete", "OBRADOR"),
                new Den("pens", "farm", "coarse_dirt*3,packed_mud,hay_block", "brown_concrete", "CORRALES"), new Den("cold", "food", "snow_block*2,packed_ice", "light_blue_concrete", "CAMARA FRIA"),
                new Den("cistern", "sewer", "smooth_stone*3,mud", "blue_concrete", "ALJIBE"), new Den("workshop", "workshop", "smooth_stone*5,light_gray_concrete*2,gravel", "yellow_concrete", "TALLER 2"),
                new Den("looms", "clothes", "oak_planks*3,spruce_planks", "pink_concrete", "COSTURA"), new Den("storage", "storage", "smooth_stone*4,gravel", "gray_concrete", "ALMACEN 2")},
            { // laboratorio
                new Den("lab", "lab", "smooth_quartz*5,white_concrete", "lime_concrete", "LABORATORIO"), new Den("surgery", "hospital", "smooth_quartz*5,white_concrete", "red_concrete", "QUIROFANO"),
                new Den("ward", "hospital", "white_concrete*3,light_gray_concrete", "light_blue_concrete", "CUARENTENA"), new Den("morgue", "bunker", "polished_andesite*3,cyan_terracotta", "cyan_concrete", "DEPOSITO"),
                new Den("cells", "police", "smooth_stone*3,gray_concrete", "black_concrete", "AISLAMIENTO"), new Den("server", "electronics", "polished_deepslate*3,deepslate_tiles", "green_concrete", "SERVIDORES"),
                new Den("office", "office", "dark_oak_planks*3,spruce_planks", "brown_concrete", "ARCHIVO"), new Den("lab", "lab", "smooth_quartz*5,white_concrete", "yellow_concrete", "MUESTRAS")},
            { // sector reservado
                new Den("armory", "bunker_armory", "polished_deepslate*3,deepslate_tiles", "red_concrete", "ARSENAL"), new Den("reactor", "industrial", "polished_blackstone_bricks*3,blackstone", "yellow_concrete", "REACTOR"),
                new Den("vault", "bunker_vault", "polished_deepslate", "yellow_concrete", "RESERVA"), new Den("cells", "police", "cobbled_deepslate*3,deepslate", "gray_concrete", "CELDAS"),
                new Den("meeting", "office", "dark_oak_planks*3,red_terracotta", "black_concrete", "JUNTA"), new Den("ruin", "bunker", "cobblestone*3,gravel,andesite", "brown_concrete", "DERRUMBE"),
                new Den("storage", "bunker", "smooth_stone*4,gravel", "orange_concrete", "EMERGENCIA"), new Den("dig", "bunker_vault", "deepslate*3,cobbled_deepslate,tuff", "gray_concrete", "AMPLIACION")}};

    /** Cuatro niveles iguales de trazado: tres pasillos a lo largo, tres que los cruzan y ocho salas con puerta a dos de ellos. */
    private void deep() {
        for (int l = 0; l < DEEP.length; l++) {
            int f = DEEP[l], y = f + 1;
            for (int k = 0; k < 8; k++) { Den d = DENS[l][k]; int x = COLX[k % 2], z = ROWZ[k / 2]; room(x, z, x + 11, z + 7, f, 5, d.floor, d.stripe); }
            for (int[] c : new int[][]{{4, 11, 7, 57}, {41, 11, 44, 57}, {CX - 2, 11, CX + 2, 57}, {4, 11, 44, 13}, {4, 33, 44, 35}, {4, 55, 44, 57}}) hallway(c[0], c[1], c[2], c[3], f);
            for (int k = 0; k < 8; k++) {
                Den d = DENS[l][k];
                int x0 = COLX[k % 2], z0 = ROWZ[k / 2], x1 = x0 + 11, z1 = z0 + 7;
                for (int x : new int[]{x0 - 1, x1 + 1}) open(x, y, z0 + 3, x, y + 2, z0 + 4);
                for (int x : new int[]{x0, x1}) for (int z = z0 + 3; z <= z0 + 4; z++) m.keepOpen(x, z);
                den(d, x0, z0, x1, z1, f, k % 2 == 0);
                int bx = k % 2 == 0 ? x0 : x1; // siempre un barril, en un rincón
                m.loot(bx, y, k < 4 ? z0 : z1, d.loot, Direction.UP);
                sign(k % 2 == 0 ? x1 + 2 : x0 - 2, y + 2, z0 + 5, k % 2 == 0 ? E : W, "black", d.name, "", "nivel -" + (l + 3), "");
            }
            for (int z = 16; z <= 52; z += 9) { lamp(CX, y + 4, z, .6); lamp(5, y + 4, z, .5); lamp(43, y + 4, z, .5); }
            for (int x = 13; x <= 37; x += 12) for (int z : new int[]{12, 34, 56}) lamp(x, y + 4, z, .5);
            pipe(CX - 2, y + 4, 12, 56); pipe(4, y + 4, 12, 56); pipe(44, y + 4, 12, 56);
            sign(CX, y + 2, 57, N, "red", "NIVEL -" + (l + 3), l == 0 ? "RESIDENCIAL" : l == 1 ? "PRODUCCION" : l == 2 ? "LABORATORIO" : "PROHIBIDO EL PASO", "", "");
            dweller(CX + 1, y, 28 + l * 5); dweller(6, y, 40); dweller(42, y, 26);
            m.spawner(l % 2 == 0 ? 42 : 6, y, 55, l < 2 ? Mobs.Kind.WALKERS : l == 2 ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.SPECIAL);
        }
        // bajadas: de la técnica al nivel -3 por el centro; después, alternando los pasillos de los lados
        for (int x = CX - 1; x <= CX + 1; x++) v.set(x, T, 23, "polished_andesite");
        open(CX - 1, T + 1, 23, CX + 1, T + 4, 23);
        flight(CX - 1, CX + 1, 22, -1, T, S);
        flight(4, 5, 16, 1, DEEP[0], N);
        flight(43, 44, 16, 1, DEEP[1], N);
        flight(4, 5, 46, 1, DEEP[2], N);
        sign(CX + 2, T + 3, 24, S, "black", "NIVELES -3 a -6", "bajando", "", "");
    }

    /** Suelo y aire de un pasillo; las paredes de fuera, con pilares y franja. */
    private void hallway(int x0, int z0, int x1, int z1, int f) {
        v.fill(x0, f, z0, x1, f, z1, B.mix("polished_andesite*5,smooth_stone*2,gravel"), r.next());
        v.fill(x0, f + 1, z0, x1, f + 5, z1, B.AIR);
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) {
            if (x >= 4 && x <= 44 && z >= 11 && z <= 57) continue;
            v.set(x, f + 2, z, (x + z) % 6 == 0 ? IRON : "yellow_concrete");
        }
    }

    /** Escalera de ocho peldaños que baja una planta; dz = hacia dónde se baja, facing = hacia donde se sube. */
    private void flight(int x0, int x1, int z0, int dz, int top, Direction facing) {
        for (int i = 0; i < 8; i++) {
            int z = z0 + dz * i, y = top - i;
            v.fill(x0, y + 1, z, x1, y + 4, z, B.AIR);
            v.fill(x0, y, z, x1, y, z, B.f("polished_andesite_stairs", facing));
            if (i < 7) v.fill(x0, top - 7, z, x1, y - 1, z, "light_gray_concrete");
            for (int x = x0; x <= x1; x++) m.keepOpen(x, z);
        }
    }

    /** Lo de dentro de una sala honda. west = columna de la izquierda. */
    private void den(Den d, int x0, int z0, int x1, int z1, int f, boolean west) {
        int y = f + 1, cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        switch (d.kind) {
            case "chapel" -> {
                for (int x = x0 + 2; x <= x1 - 2; x += 2) for (int z = z0 + 1; z <= z1 - 1; z++) if (z != cz && z != cz + 1) v.set(x, y, z, B.f("another_furniture:spruce_bench|spruce_stairs", W));
                v.set(x1, y, cz, "chiseled_stone_bricks"); v.set(x1, y + 1, cz, "candle[candles=4,lit=true]"); v.set(x1, y, cz + 1, "chiseled_stone_bricks"); v.set(x1, y + 1, cz + 1, "candle[candles=3,lit=true]");
                for (int k = 2; k <= 4; k++) v.set(x1, y + k, z0 + 1, "dark_oak_planks"); v.set(x1, y + 3, z0, "dark_oak_planks"); v.set(x1, y + 3, z0 + 2, "dark_oak_planks");
            }
            case "gym" -> {
                for (int x = x0 + 2; x <= x1 - 2; x += 3) { v.set(x, y, z0, "target"); v.set(x, y, z1, "anvil[facing=east]"); v.set(x, y + 4, cz, "chain"); v.set(x, y + 3, cz, "chain"); v.set(x, y + 2, cz, "hay_block"); }
            }
            case "mushrooms" -> {
                for (int x = x0 + 1; x <= x1 - 1; x++) for (int z = z0; z <= z1; z++) if (z != cz && z != cz + 1 && r.chance(.45)) v.set(x, y, z, r.pick("brown_mushroom", "red_mushroom", "brown_mushroom", "moss_carpet"));
                for (int x = x0 + 2; x <= x1 - 2; x += 4) v.set(x, y + 4, cz, "ochre_froglight");
            }
            case "pens" -> {
                for (int x = x0 + 3; x <= x1; x += 4) for (int z = z0; z <= z1; z++) if (z < cz || z > cz + 1) v.set(x, y, z, "spruce_fence");
                for (int k = 0; k < 8; k++) { int x = r.i(x0, x1), z = r.chance(.5) ? r.i(z0, z0 + 1) : r.i(z1 - 1, z1); if (v.empty(x, y, z)) v.set(x, y, z, r.pick("hay_block", "bone_block", "cauldron", "skeleton_skull[rotation=" + r.i(16) + "]")); }
            }
            case "cistern" -> {
                for (int x = x0 + 2; x <= x1 - 2; x++) for (int z = z0 + 1; z <= z1 - 1; z++) v.set(x, y, z, x == x0 + 2 || x == x1 - 2 || z == z0 + 1 || z == z1 - 1 ? "smooth_stone" : "water");
                for (int x = x0; x <= x1; x += 11) for (int k = 0; k < 4; k++) v.set(x, y + k, z0, "create:fluid_tank[bottom=" + (k == 0) + ",top=" + (k == 3) + ",shape=plain]|waxed_copper_block");
            }
            case "cold" -> {
                for (int x = x0 + 1; x <= x1 - 1; x += 3) for (int z = z0; z <= z1; z++) if (z != cz && z != cz + 1) for (int k = 0; k < 3; k++) if (r.chance(.7)) v.set(x, y + k, z, r.pick("packed_ice", "snow_block", "barrel", "dried_kelp_block", "bone_block"));
                for (int z = z0; z <= z1; z += 7) m.loot(x1 - 2, y, z, "food", Direction.UP);
            }
            case "looms" -> {
                for (int x = x0 + 2; x <= x1 - 2; x += 3) for (int z = z0 + 1; z <= z1; z += 5) { v.set(x, y, z, "loom[facing=south]"); m.chair(x, y, z + (z == z0 + 1 ? 1 : -1), z == z0 + 1 ? N : S); }
                for (int x = x0; x <= x1; x++) if (r.chance(.6)) v.set(x, y, z0, r.pick("white_wool", "gray_wool", "blue_wool", "red_wool"));
            }
            case "morgue" -> {
                for (int x = x0 + 2; x <= x1 - 2; x += 3) { for (int z = z0 + 1; z <= z0 + 2; z++) v.set(x, y, z, "smooth_quartz_slab"); v.set(x, y + 1, z0 + 1, r.chance(.6) ? "skeleton_skull[rotation=8]" : "white_carpet"); }
                for (int x = x0 + 1; x <= x1 - 1; x++) for (int k = 0; k < 3; k++) v.set(x, y + k, z1, "iron_block");
                for (int x = x0 + 1; x <= x1 - 1; x++) for (int k = 0; k < 3; k++) v.set(x, y + k, z1 - 1, x % 2 == 0 ? "iron_trapdoor[open=true,facing=north]" : "air");
            }
            case "cells" -> {
                for (int x = x0; x <= x1; x++) {
                    int c = (x - x0) % 4;
                    for (int k = 0; k < 5; k++) { if (c != 1) v.set(x, y + k, z0 + 2, BARS); if (c == 3) for (int z = z0; z < z0 + 2; z++) v.set(x, y + k, z, BARS); }
                    if (c == 0) m.bed(x, y, z0, N);
                }
                for (int x = x0 + 1; x <= x1; x += 4) if (r.chance(.6)) v.set(x + 1, y, z0, r.pick("skeleton_skull[rotation=3]", "cauldron", "brown_carpet"));
            }
            case "reactor" -> {
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) { boolean rim = Math.max(Math.abs(a), Math.abs(b)) == 2; v.set(cx + a, f + 1, cz + b, rim ? Energy.SHIELD : "magma_block"); if (!rim) for (int k = 2; k <= 4; k++) v.set(cx + a, f + k, cz + b, a == 0 && b == 0 ? Energy.REACTOR_CORE : "green_stained_glass"); v.set(cx + a, f + 5, cz + b, Energy.LEAD); }
                for (int x = x0; x <= x1; x += 11) for (int z = z0; z <= z1; z += 7) for (int k = 0; k < 5; k++) v.set(x, y + k, z, Energy.COOLER);
                decal(cx - 3, y + 2, z0, "radioactive", S); sign(cx, y + 2, z0, S, "red", "NUCLEO", "NO ABRIR", "", "");
            }
            case "vault" -> {
                for (int x = x0 + 1; x <= x1 - 1; x += 3) { for (int z = z0; z <= z1; z++) if (z < cz || z > cz + 1) v.set(x, y, z, r.pick("create:brass_block|gold_block", "raw_gold_block", "lapis_block", "copper_block", "barrel")); m.loot(x, y + 1, z0 + 1, "bunker_vault", Direction.UP); }
                m.spawner(x1 - 1, y, z1 - 1, Mobs.Kind.SPECIAL);
            }
            case "ruin" -> {
                for (int k = 0; k < 90; k++) { int x = r.i(x0, x1), z = r.i(z0, z1); if (z == cz || z == cz + 1) continue; for (int h = 0; h < 3; h++) if (v.empty(x, y + h, z) && !v.empty(x, y + h - 1, z) && r.chance(1 - h * .35)) { v.set(x, y + h, z, r.pick("cobblestone", "cobblestone", "andesite", "mossy_cobblestone", "cobblestone_slab")); break; } }
                for (int k = 0; k < 10; k++) { int x = r.i(x0, x1), z = r.i(z0, z1); if (v.empty(x, y + 4, z)) v.set(x, y + 4, z, "cobweb"); }
                m.spawner(cx, y, z0, Mobs.Kind.SEWER);
            }
            case "dig" -> { // frente de excavación a medias
                for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (z < cz - 1 || z > cz + 2) { int h = (west ? x1 - x : x - x0) < 4 ? 2 : r.i(0, 1); /* más escombro contra el fondo */ for (int k = 0; k < h; k++) if (r.chance(.7)) v.set(x, y + k, z, r.pick("deepslate", "cobbled_deepslate", "tuff", "deepslate", "deepslate_iron_ore", "deepslate_redstone_ore")); }
                for (int x = x0 + 1; x <= x1 - 1; x += 4) for (int z : new int[]{cz - 2, cz + 3}) for (int k = 0; k < 5; k++) v.set(x, y + k, z, k == 4 ? "stripped_spruce_log" : "spruce_fence");
            }
            default -> {
                m.color = d.kind.equals("bedroom") ? r.pick("blue", "red", "green", "brown") : "white";
                m.furnish(d.kind, x0, z0, x1, z1, y, 5);
                if (d.kind.equals("bedroom")) for (int x = x0 + 2; x <= x1 - 2; x += 3) m.bed(x, y, z0, N);
                m.color = "blue";
            }
        }
    }

    /** Respiradero: escalera desde el dormitorio; de ahí al aire libre la sigue BunkerGen. */
    private void vent(int x, int z) {
        for (int y = A + 1; y < G; y++) { v.set(x, y, z, "ladder[facing=south]"); if (y < A + 7) v.set(x, y, z - 1, y < A + 6 ? SHEET : "gray_concrete"); }
        sign(x + 1, A + 3, z - 1, S, "black", "RESPIRADERO", "NO TREPAR");
    }

    /** Humedad, telarañas y losas caídas: nada que deje entrar la tierra. */
    private void decay() {
        for (int k = 0; k < 1500; k++) {
            int x = r.i(4, 44), z = r.i(11, 56), f = r.pick(A, T, DEEP[0], DEEP[1], DEEP[2], DEEP[3]);
            if (!v.empty(x, f + 1, z) || v.empty(x, f, z) || v.get(x, f, z) == null || v.get(x, f + 1, z) == null || !v.solid(x, f, z)) continue;
            double q = r.d();
            if (q < .2) v.set(x, f + 1, z, r.pick("cobblestone_slab", "gray_carpet", "stone_button[face=floor]", "light_gray_carpet"));
            else if (q < .3) v.set(x, f + 1, z, "moss_carpet");
            else if (q < .36 && v.empty(x, f + 5, z)) v.set(x, f + 5, z, "cobweb");
        }
        for (int k = 0; k < 500; k++) { // manchas en las paredes
            int x = r.i(3, 45), z = r.i(12, 57), y = r.i(DEEP[3] + 1, G + 5);
            BlockState s = v.get(x, y, z);
            if (s != null && s == B.s("light_gray_concrete")) v.set(x, y, z, r.pick("light_gray_terracotta", "cracked_stone_bricks", "mossy_stone_bricks", "cyan_terracotta"));
        }
    }
}
