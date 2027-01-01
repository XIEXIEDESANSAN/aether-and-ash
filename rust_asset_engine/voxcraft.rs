use std::fs;
use std::path::Path;

// ============================================================
// Minimal Zero-Dependency PNG Encoder (Stored-Block Zlib)
// ============================================================
fn crc32(data: &[u8]) -> u32 {
    let mut crc: u32 = 0xFFFFFFFF;
    for &b in data {
        crc ^= b as u32;
        for _ in 0..8 {
            if (crc & 1) != 0 {
                crc = (crc >> 1) ^ 0xEDB88320;
            } else {
                crc >>= 1;
            }
        }
    }
    !crc
}

fn adler32(data: &[u8]) -> u32 {
    let mut a: u32 = 1;
    let mut b: u32 = 0;
    for &byte in data {
        a = (a + byte as u32) % 65521;
        b = (b + a) % 65521;
    }
    (b << 16) | a
}

fn push_chunk(out: &mut Vec<u8>, chunk_type: &[u8; 4], data: &[u8]) {
    out.extend_from_slice(&(data.len() as u32).to_be_bytes());
    let mut buf = Vec::with_capacity(4 + data.len());
    buf.extend_from_slice(chunk_type);
    buf.extend_from_slice(data);
    let c = crc32(&buf);
    out.extend_from_slice(&buf);
    out.extend_from_slice(&c.to_be_bytes());
}

fn write_png(path: &str, w: usize, h: usize, rgba: &[u8]) {
    if let Some(parent) = Path::new(path).parent() {
        fs::create_dir_all(parent).unwrap();
    }
    let mut raw = Vec::with_capacity(h * (1 + w * 4));
    for y in 0..h {
        raw.push(0); // filter type 0 (None)
        let row_start = y * w * 4;
        raw.extend_from_slice(&rgba[row_start..row_start + w * 4]);
    }
    // Zlib stream with uncompressed DEFLATE blocks (max 65535 bytes each)
    let mut z = Vec::new();
    z.push(0x78);
    z.push(0x01);
    let mut pos = 0;
    while pos < raw.len() {
        let remain = raw.len() - pos;
        let len = remain.min(65535);
        let is_last = if pos + len >= raw.len() { 1u8 } else { 0u8 };
        z.push(is_last);
        let len16 = len as u16;
        z.extend_from_slice(&len16.to_le_bytes());
        z.extend_from_slice(&(!len16).to_le_bytes());
        z.extend_from_slice(&raw[pos..pos + len]);
        pos += len;
    }
    z.extend_from_slice(&adler32(&raw).to_be_bytes());

    let mut png = Vec::new();
    png.extend_from_slice(&[137, 80, 78, 71, 13, 10, 26, 10]);
    let mut ihdr = Vec::with_capacity(13);
    ihdr.extend_from_slice(&(w as u32).to_be_bytes());
    ihdr.extend_from_slice(&(h as u32).to_be_bytes());
    ihdr.push(8); // bit depth
    ihdr.push(6); // RGBA
    ihdr.push(0);
    ihdr.push(0);
    ihdr.push(0);
    push_chunk(&mut png, b"IHDR", &ihdr);
    push_chunk(&mut png, b"IDAT", &z);
    push_chunk(&mut png, b"IEND", &[]);
    fs::write(path, png).unwrap();
}

// ============================================================
// Pixel Canvas & Deterministic PRNG
// ============================================================
#[derive(Clone)]
struct Canvas {
    w: usize,
    h: usize,
    px: Vec<[u8; 4]>,
}

impl Canvas {
    fn new(w: usize, h: usize) -> Self {
        Self { w, h, px: vec![[0, 0, 0, 0]; w * h] }
    }
    fn fill(&mut self, c: [u8; 4]) {
        for p in &mut self.px { *p = c; }
    }
    fn set(&mut self, x: i32, y: i32, c: [u8; 4]) {
        if x >= 0 && y >= 0 && (x as usize) < self.w && (y as usize) < self.h {
            self.px[y as usize * self.w + x as usize] = c;
        }
    }
    fn get(&self, x: i32, y: i32) -> [u8; 4] {
        if x >= 0 && y >= 0 && (x as usize) < self.w && (y as usize) < self.h {
            self.px[y as usize * self.w + x as usize]
        } else {
            [0, 0, 0, 0]
        }
    }
    fn rect(&mut self, x0: i32, y0: i32, w: i32, h: i32, c: [u8; 4]) {
        for y in y0..y0 + h {
            for x in x0..x0 + w {
                self.set(x, y, c);
            }
        }
    }
    fn to_bytes(&self) -> Vec<u8> {
        let mut out = Vec::with_capacity(self.w * self.h * 4);
        for p in &self.px { out.extend_from_slice(p); }
        out
    }
    fn save(&self, path: &str) {
        write_png(path, self.w, self.h, &self.to_bytes());
    }
    fn outline(&mut self, col: [u8; 4]) {
        let snap = self.clone();
        for y in 0..self.h as i32 {
            for x in 0..self.w as i32 {
                if snap.get(x, y)[3] == 0 {
                    let mut adj = false;
                    for (dx, dy) in [(-1,0),(1,0),(0,-1),(0,1)] {
                        if snap.get(x + dx, y + dy)[3] > 0 { adj = true; break; }
                    }
                    if adj { self.set(x, y, col); }
                }
            }
        }
    }
}

fn hash2(x: i32, y: i32, seed: u32) -> u32 {
    let mut h = (x as u32).wrapping_mul(374761393)
        ^ (y as u32).wrapping_mul(668265263)
        ^ seed.wrapping_mul(2246822519);
    h = (h ^ (h >> 13)).wrapping_mul(1274126177);
    h ^ (h >> 16)
}

fn shade(c: [u8; 4], delta: i32) -> [u8; 4] {
    [
        (c[0] as i32 + delta).clamp(0, 255) as u8,
        (c[1] as i32 + delta).clamp(0, 255) as u8,
        (c[2] as i32 + delta).clamp(0, 255) as u8,
        c[3],
    ]
}

fn mix(a: [u8; 4], b: [u8; 4], t: f32) -> [u8; 4] {
    let k = t.clamp(0.0, 1.0);
    [
        (a[0] as f32 * (1.0 - k) + b[0] as f32 * k) as u8,
        (a[1] as f32 * (1.0 - k) + b[1] as f32 * k) as u8,
        (a[2] as f32 * (1.0 - k) + b[2] as f32 * k) as u8,
        255,
    ]
}

// ============================================================
// Unified Aether & Ash Palette
// ============================================================
const DARK_OUTLINE: [u8; 4] = [18, 16, 24, 255];
const OBSIDIAN: [u8; 4]     = [34, 30, 46, 255];
const ASH_STONE: [u8; 4]    = [78, 76, 86, 255];
const DEEPSLATE: [u8; 4]    = [56, 58, 66, 255];
const CINDER_DARK: [u8; 4]  = [68, 42, 40, 255];
const CINDER_MAIN: [u8; 4]  = [168, 76, 48, 255];
const CINDER_GLOW: [u8; 4]  = [255, 164, 58, 255];
const AETHER_DARK: [u8; 4]  = [28, 76, 112, 255];
const AETHER_MAIN: [u8; 4]  = [64, 198, 232, 255];
const AETHER_GLOW: [u8; 4]  = [178, 246, 255, 255];
const BRASS_DARK: [u8; 4]   = [118, 86, 36, 255];
const BRASS_MAIN: [u8; 4]   = [206, 162, 74, 255];
const BRASS_HI: [u8; 4]     = [246, 222, 134, 255];
const CRIMSON_MAIN: [u8; 4] = [196, 32, 58, 255];
const CRIMSON_HI: [u8; 4]   = [255, 96, 118, 255];
const VOID_MAIN: [u8; 4]    = [118, 46, 186, 255];
const VOID_HI: [u8; 4]      = [198, 124, 255, 255];
const BLIGHT_MAIN: [u8; 4]  = [76, 168, 74, 255];
const BLIGHT_HI: [u8; 4]    = [154, 234, 102, 255];
const FROST_MAIN: [u8; 4]   = [142, 206, 242, 255];
const WOOD_HANDLE: [u8; 4]  = [114, 76, 46, 255];

// ============================================================
// Procedural Block Generators
// ============================================================
fn gen_stone_base(base: [u8; 4], seed: u32) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for y in 0..16 {
        for x in 0..16 {
            let n = (hash2(x, y, seed) % 21) as i32 - 10;
            let brick_edge = (y % 8 == 0) || ((x + (y / 8) * 4) % 8 == 0);
            let d = if brick_edge { n - 14 } else { n };
            c.set(x, y, shade(base, d));
        }
    }
    c
}

fn gen_ore_block(stone: [u8; 4], ore: [u8; 4], glow: [u8; 4], seed: u32) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for y in 0..16 {
        for x in 0..16 {
            let n = (hash2(x, y, seed) % 19) as i32 - 9;
            c.set(x, y, shade(stone, n));
        }
    }
    let clusters = [(3,3),(4,3),(4,4),(10,4),(11,4),(11,5),(10,5),(5,10),(6,10),(6,11),(5,11),(11,11),(12,11),(12,12)];
    for &(x, y) in &clusters {
        c.set(x, y, ore);
    }
    for &(x, y) in &[(4,3),(11,4),(6,10),(12,11)] {
        c.set(x, y, glow);
    }
    c
}

fn gen_metal_block(main: [u8; 4], hi: [u8; 4], dark: [u8; 4], seed: u32) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for y in 0..16 {
        for x in 0..16 {
            let border = x == 0 || y == 0 || x == 15 || y == 15;
            let inner = x == 1 || y == 1 || x == 14 || y == 14;
            let col = if border {
                dark
            } else if inner {
                if x == 1 || y == 1 { hi } else { shade(main, -22) }
            } else {
                let n = (hash2(x, y, seed) % 11) as i32 - 5;
                let diag = if (x + y) % 7 == 0 { 14 } else { 0 };
                shade(main, n + diag)
            };
            c.set(x, y, col);
        }
    }
    // Corner rivets
    for &(x, y) in &[(2,2),(13,2),(2,13),(13,13)] {
        c.set(x, y, dark);
    }
    c
}

fn gen_machine_frame(accent: [u8; 4], glow: [u8; 4], is_front: bool, active: bool, seed: u32) -> Canvas {
    let mut c = gen_metal_block(OBSIDIAN, ASH_STONE, DARK_OUTLINE, seed);
    // Brass corner trims
    for &(x, y) in &[(1,1),(2,1),(1,2),(14,1),(13,1),(14,2),(1,14),(2,14),(1,13),(14,14),(13,14),(14,13)] {
        c.set(x, y, BRASS_MAIN);
    }
    if is_front {
        c.rect(4, 4, 8, 8, DARK_OUTLINE);
        let core = if active { glow } else { accent };
        c.rect(5, 5, 6, 6, core);
        c.rect(6, 6, 4, 4, if active { [255, 255, 240, 255] } else { shade(core, 25) });
        // Vent slats
        for x in 4..12 {
            if x % 2 == 0 { c.set(x, 13, BRASS_DARK); }
        }
    } else {
        // Side/top runes & coil vents
        c.rect(5, 5, 6, 6, shade(OBSIDIAN, -10));
        for i in 5..11 {
            c.set(i, 7, accent);
            c.set(i, 8, accent);
        }
    }
    c
}

fn gen_runic_altar_top() -> Canvas {
    let mut c = gen_metal_block(OBSIDIAN, VOID_MAIN, DARK_OUTLINE, 77);
    // Glowing rune circle
    for y in 2..14 {
        for x in 2..14 {
            let dx = x as f32 - 7.5;
            let dy = y as f32 - 7.5;
            let r = (dx * dx + dy * dy).sqrt();
            if (r - 5.0).abs() < 0.75 {
                c.set(x, y, AETHER_MAIN);
            } else if r < 2.2 {
                c.set(x, y, AETHER_GLOW);
            }
        }
    }
    c
}

fn gen_boss_altar_top() -> Canvas {
    let mut c = gen_metal_block(OBSIDIAN, CRIMSON_MAIN, DARK_OUTLINE, 99);
    for i in 3..13 {
        c.set(i, i, CRIMSON_HI);
        c.set(15 - i, i, CRIMSON_HI);
    }
    c.rect(6, 6, 4, 4, CINDER_GLOW);
    c
}

// ============================================================
// Procedural Item Generators (16x16 with crisp outlines)
// ============================================================
fn gen_ingot(main: [u8; 4], hi: [u8; 4], dark: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    let pts = [
        (5,5),(6,5),(7,5),(8,5),(9,5),(10,5),
        (4,6),(5,6),(6,6),(7,6),(8,6),(9,6),(10,6),(11,6),
        (3,7),(4,7),(5,7),(6,7),(7,7),(8,7),(9,7),(10,7),(11,7),(12,7),
        (3,8),(4,8),(5,8),(6,8),(7,8),(8,8),(9,8),(10,8),(11,8),(12,8),
        (4,9),(5,9),(6,9),(7,9),(8,9),(9,9),(10,9),(11,9),
        (5,10),(6,10),(7,10),(8,10),(9,10),(10,10),
    ];
    for &(x, y) in &pts {
        let col = if y <= 6 { hi } else if y >= 9 { dark } else { main };
        c.set(x, y, col);
    }
    c.set(6, 6, [255, 255, 255, 255]);
    c.set(7, 6, [255, 255, 255, 255]);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_shard(main: [u8; 4], hi: [u8; 4], dark: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for y in 2..14 {
        let half = if y < 8 { (y - 1) / 2 } else { (14 - y) / 2 };
        for x in (8 - half)..=(8 + half) {
            let col = if x < 8 { hi } else if x == 8 { main } else { dark };
            c.set(x, y, col);
        }
    }
    c.set(7, 4, [255, 255, 255, 255]);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_dust(main: [u8; 4], hi: [u8; 4], seed: u32) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for y in 4..13 {
        for x in 3..13 {
            let dx = x as f32 - 7.5;
            let dy = y as f32 - 8.5;
            if dx * dx * 0.8 + dy * dy * 1.1 < 18.0 {
                let r = hash2(x, y, seed) % 4;
                if r != 0 {
                    c.set(x, y, if r == 1 { hi } else if r == 2 { main } else { shade(main, -25) });
                }
            }
        }
    }
    c.outline(DARK_OUTLINE);
    c
}

fn gen_sword(blade: [u8; 4], glow: [u8; 4], guard: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    // Diagonal blade from (13,2) to (5,10)
    for i in 0..9 {
        let x = 13 - i;
        let y = 2 + i;
        c.set(x, y, glow);
        c.set(x - 1, y, blade);
        c.set(x, y + 1, shade(blade, -28));
    }
    c.set(13, 2, [255, 255, 255, 255]);
    // Crossguard
    for &(x, y) in &[(4,9),(5,10),(6,11),(7,12),(5,9),(6,10)] {
        c.set(x, y, guard);
    }
    // Handle & pommel
    c.set(4, 11, WOOD_HANDLE);
    c.set(3, 12, WOOD_HANDLE);
    c.set(2, 13, guard);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_pickaxe(head: [u8; 4], hi: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for i in 0..9 {
        c.set(3 + i, 12 - i, WOOD_HANDLE);
    }
    for &(x, y) in &[(5,3),(6,3),(7,3),(8,3),(9,3),(10,4),(11,5),(12,6),(12,7),(12,8),(12,9),(11,10)] {
        c.set(x, y, head);
    }
    for &(x, y) in &[(6,3),(7,3),(8,3),(10,4),(11,5),(12,6),(12,7)] {
        c.set(x, y, hi);
    }
    c.outline(DARK_OUTLINE);
    c
}

fn gen_staff(orb: [u8; 4], hi: [u8; 4], shaft: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for i in 0..9 {
        c.set(2 + i, 13 - i, shaft);
    }
    c.rect(10, 2, 4, 4, orb);
    c.set(11, 3, hi);
    c.set(12, 3, [255, 255, 255, 255]);
    c.set(9, 5, BRASS_MAIN);
    c.set(10, 6, BRASS_MAIN);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_book(cover: [u8; 4], trim: [u8; 4], gem: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    c.rect(3, 2, 10, 12, cover);
    c.rect(4, 3, 8, 10, shade(cover, 16));
    c.rect(3, 2, 2, 12, shade(cover, -25)); // spine
    c.rect(5, 3, 7, 1, trim);
    c.rect(5, 12, 7, 1, trim);
    c.rect(12, 4, 1, 8, [235, 226, 200, 255]); // pages
    c.rect(7, 6, 3, 4, gem);
    c.set(8, 7, [255, 255, 255, 255]);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_flask(liquid: [u8; 4], hi: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    c.rect(6, 2, 4, 2, BRASS_MAIN);
    c.rect(7, 4, 2, 2, [190, 210, 220, 255]);
    c.rect(4, 6, 8, 7, [160, 188, 204, 255]);
    c.rect(5, 8, 6, 4, liquid);
    c.set(6, 8, hi);
    c.set(7, 8, hi);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_core_orb(outer: [u8; 4], inner: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for y in 3..13 {
        for x in 3..13 {
            let dx = x as f32 - 7.5;
            let dy = y as f32 - 7.5;
            let r = (dx * dx + dy * dy).sqrt();
            if r < 4.8 {
                let col = if r < 2.2 { inner } else if r < 3.5 { mix(inner, outer, 0.5) } else { outer };
                c.set(x, y, col);
            }
        }
    }
    c.set(6, 6, [255, 255, 255, 255]);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_armor_icon(slot: &str, main: [u8; 4], hi: [u8; 4], accent: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    match slot {
        "helmet" => {
            c.rect(4, 4, 8, 7, main);
            c.rect(5, 3, 6, 2, hi);
            c.rect(5, 8, 6, 2, DARK_OUTLINE); // visor
            c.rect(6, 8, 4, 1, accent);
        }
        "chestplate" => {
            c.rect(3, 3, 10, 10, main);
            c.rect(6, 3, 4, 2, [0, 0, 0, 0]);
            c.rect(4, 4, 8, 2, hi);
            c.rect(7, 6, 2, 4, accent);
        }
        "leggings" => {
            c.rect(4, 3, 8, 4, main);
            c.rect(4, 7, 3, 6, main);
            c.rect(9, 7, 3, 6, main);
            c.rect(4, 3, 8, 1, hi);
            c.rect(7, 4, 2, 2, accent);
        }
        _ => { // boots
            c.rect(3, 7, 4, 6, main);
            c.rect(9, 7, 4, 6, main);
            c.rect(3, 11, 4, 2, accent);
            c.rect(9, 11, 4, 2, accent);
        }
    }
    c.outline(DARK_OUTLINE);
    c
}

fn gen_gadget(kind: &str) -> Canvas {
    let mut c = Canvas::new(16, 16);
    match kind {
        "grapple" => {
            for i in 0..7 { c.set(3 + i, 12 - i, BRASS_MAIN); }
            c.rect(9, 3, 4, 4, ASH_STONE);
            c.set(13, 2, AETHER_GLOW);
            c.set(8, 2, AETHER_GLOW);
            c.set(13, 7, AETHER_GLOW);
        }
        "scanner" => {
            c.rect(4, 3, 8, 10, OBSIDIAN);
            c.rect(5, 4, 6, 4, AETHER_MAIN);
            c.set(7, 5, [255, 255, 255, 255]);
            c.rect(5, 9, 2, 2, BRASS_MAIN);
            c.rect(9, 9, 2, 2, CRIMSON_HI);
            c.rect(11, 1, 1, 3, BRASS_HI);
        }
        "crossbow" => {
            for i in 0..10 { c.set(3 + i, 12 - i, OBSIDIAN); }
            for i in 0..9 { c.set(3 + i, 4 + i, BRASS_MAIN); }
            c.rect(9, 4, 4, 3, AETHER_MAIN);
            c.set(12, 3, AETHER_GLOW);
        }
        "crown" => {
            c.rect(3, 8, 10, 4, BRASS_MAIN);
            c.rect(3, 5, 2, 3, BRASS_HI);
            c.rect(7, 4, 2, 4, BRASS_HI);
            c.rect(11, 5, 2, 3, BRASS_HI);
            c.set(8, 9, AETHER_GLOW);
            c.set(5, 9, CRIMSON_HI);
            c.set(11, 9, VOID_HI);
        }
        "bandage" => {
            c.rect(4, 5, 8, 6, [232, 224, 210, 255]);
            c.rect(5, 6, 6, 4, [246, 240, 230, 255]);
            c.rect(7, 6, 2, 4, CRIMSON_MAIN);
            c.rect(6, 7, 4, 2, CRIMSON_MAIN);
        }
        "cell" => {
            c.rect(5, 3, 6, 10, BRASS_MAIN);
            c.rect(6, 4, 4, 8, OBSIDIAN);
            c.rect(6, 5, 4, 6, AETHER_MAIN);
            c.rect(7, 6, 2, 4, AETHER_GLOW);
        }
        "shield" => {
            c.rect(4, 3, 8, 7, OBSIDIAN);
            c.rect(5, 10, 6, 2, OBSIDIAN);
            c.rect(6, 12, 4, 1, OBSIDIAN);
            c.rect(5, 4, 6, 5, AETHER_DARK);
            c.rect(7, 5, 2, 4, AETHER_GLOW);
            c.rect(6, 6, 4, 2, AETHER_MAIN);
        }
        _ => {
            c.rect(4, 4, 8, 8, BRASS_MAIN);
            c.rect(6, 6, 4, 4, AETHER_MAIN);
        }
    }
    c.outline(DARK_OUTLINE);
    c
}

// ============================================================
// Armor Layer Texture (64x32) & Entity Texture (64x64)
// ============================================================
fn gen_armor_layer(main: [u8; 4], hi: [u8; 4], accent: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(64, 32);
    c.fill(main);
    for y in 0..32 {
        for x in 0..64 {
            let n = (hash2(x, y, 31) % 13) as i32 - 6;
            let col = if y % 8 == 0 || x % 8 == 0 {
                shade(main, -26)
            } else if (x + y) % 11 == 0 {
                hi
            } else if (x % 16 == 4 && y % 16 == 4) {
                accent
            } else {
                shade(main, n)
            };
            c.set(x, y, col);
        }
    }
    c
}

fn gen_mob_skin(body: [u8; 4], trim: [u8; 4], eye: [u8; 4], seed: u32) -> Canvas {
    let mut c = Canvas::new(64, 64);
    for y in 0..64 {
        for x in 0..64 {
            let n = (hash2(x, y, seed) % 19) as i32 - 9;
            let col = if (x % 16 == 0 || y % 16 == 0) { trim } else { shade(body, n) };
            c.set(x, y, col);
        }
    }
    // Glowing eyes on standard biped head front (8..16, 8..16)
    c.rect(8, 8, 8, 8, shade(body, -18));
    c.rect(9, 11, 2, 2, eye);
    c.rect(13, 11, 2, 2, eye);
    // Glowing chest core (20..28, 20..32)
    c.rect(22, 22, 4, 4, trim);
    c.rect(23, 23, 2, 2, eye);
    c
}

fn gen_machine_gui(accent: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(176, 166);
    c.fill([36, 34, 44, 255]);
    // Outer brass frame
    for x in 0..176 {
        c.set(x, 0, BRASS_HI); c.set(x, 1, BRASS_MAIN);
        c.set(x, 164, BRASS_DARK); c.set(x, 165, DARK_OUTLINE);
    }
    for y in 0..166 {
        c.set(0, y, BRASS_HI); c.set(1, y, BRASS_MAIN);
        c.set(174, y, BRASS_DARK); c.set(175, y, DARK_OUTLINE);
    }
    // Energy bar frame (left: x=14..28, y=18..70)
    c.rect(13, 17, 16, 54, DARK_OUTLINE);
    c.rect(14, 18, 14, 52, [20, 20, 28, 255]);
    // Progress arrow track (x=76..100, y=35..51)
    c.rect(76, 38, 24, 10, [24, 24, 34, 255]);
    c.rect(77, 39, 22, 8, shade(accent, -40));
    // Machine slots (inputs & output)
    let draw_slot = |c: &mut Canvas, sx: i32, sy: i32| {
        c.rect(sx - 1, sy - 1, 18, 18, DARK_OUTLINE);
        c.rect(sx, sy, 16, 16, [54, 52, 64, 255]);
        c.rect(sx, sy, 16, 1, [26, 24, 34, 255]);
        c.rect(sx, sy, 1, 16, [26, 24, 34, 255]);
    };
    draw_slot(&mut c, 48, 26);
    draw_slot(&mut c, 48, 48);
    draw_slot(&mut c, 116, 35);
    // Player inventory 9x3 + hotbar
    for row in 0..3 {
        for col in 0..9 {
            draw_slot(&mut c, 8 + col * 18, 84 + row * 18);
        }
    }
    for col in 0..9 {
        draw_slot(&mut c, 8 + col * 18, 142);
    }
    c
}

// ============================================================
// 3D Cuboid Model Definition + MC JSON Writer + Software 3D Rasterizer
// ============================================================
#[derive(Clone)]
struct Cuboid {
    from: [f32; 3],
    to: [f32; 3],
    tex_top: String,
    tex_side: String,
    color_top: [u8; 4],
    color_side: [u8; 4],
}

fn write_cuboid_mc_json(path: &str, particle: &str, cuboids: &[Cuboid]) {
    if let Some(parent) = Path::new(path).parent() {
        fs::create_dir_all(parent).unwrap();
    }
    let mut s = String::from("{\n  \"parent\": \"minecraft:block/block\",\n  \"textures\": {\n");
    s.push_str(&format!("    \"particle\": \"{}\",\n", particle));
    let mut tex_list: Vec<String> = Vec::new();
    for cb in cuboids {
        if !tex_list.contains(&cb.tex_top) { tex_list.push(cb.tex_top.clone()); }
        if !tex_list.contains(&cb.tex_side) { tex_list.push(cb.tex_side.clone()); }
    }
    for (i, t) in tex_list.iter().enumerate() {
        let comma = if i + 1 < tex_list.len() { "," } else { "" };
        s.push_str(&format!("    \"t{}\": \"{}\"{}\n", i, t, comma));
    }
    s.push_str("  },\n  \"elements\": [\n");
    for (idx, cb) in cuboids.iter().enumerate() {
        let ti = tex_list.iter().position(|x| x == &cb.tex_top).unwrap();
        let si = tex_list.iter().position(|x| x == &cb.tex_side).unwrap();
        let comma = if idx + 1 < cuboids.len() { "," } else { "" };
        s.push_str(&format!(
            "    {{\n      \"from\": [{}, {}, {}],\n      \"to\": [{}, {}, {}],\n      \"faces\": {{\n        \"up\": {{\"texture\": \"#t{}\"}},\n        \"down\": {{\"texture\": \"#t{}\"}},\n        \"north\": {{\"texture\": \"#t{}\"}},\n        \"south\": {{\"texture\": \"#t{}\"}},\n        \"east\": {{\"texture\": \"#t{}\"}},\n        \"west\": {{\"texture\": \"#t{}\"}}\n      }}\n    }}{}\n",
            cb.from[0], cb.from[1], cb.from[2],
            cb.to[0], cb.to[1], cb.to[2],
            ti, ti, si, si, si, si, comma
        ));
    }
    s.push_str("  ]\n}\n");
    fs::write(path, s).unwrap();
}

// Isometric 3D Software Rasterizer for Visual Model QA
fn render_iso_model(cuboids: &[Cuboid], size: usize) -> Canvas {
    let mut c = Canvas::new(size, size);
    c.fill([24, 24, 34, 255]);
    let mut zbuf = vec![-1e9_f32; size * size];
    let scale = (size as f32) / 30.0;
    let cx = size as f32 * 0.5;
    let cy = size as f32 * 0.72;

    let project = |x: f32, y: f32, z: f32| -> (f32, f32, f32) {
        let px = cx + (x - z) * 0.866 * scale;
        let py = cy - y * scale + (x + z) * 0.45 * scale;
        let depth = x + z + y * 0.35;
        (px, py, depth)
    };

    for cb in cuboids {
        let steps = 22;
        // Draw 3 visible faces in standard isometric view: +Y (top), +Z (front-left), +X (front-right)
        for u in 0..=steps {
            for v in 0..=steps {
                let fu = u as f32 / steps as f32;
                let fv = v as f32 / steps as f32;
                // Top face (+Y)
                {
                    let x = cb.from[0] + (cb.to[0] - cb.from[0]) * fu;
                    let z = cb.from[2] + (cb.to[2] - cb.from[2]) * fv;
                    let y = cb.to[1];
                    let (px, py, d) = project(x - 8.0, y, z - 8.0);
                    let ix = px as i32; let iy = py as i32;
                    if ix >= 0 && iy >= 0 && (ix as usize) < size && (iy as usize) < size {
                        let idx = iy as usize * size + ix as usize;
                        if d > zbuf[idx] {
                            zbuf[idx] = d;
                            let edge = u == 0 || u == steps || v == 0 || v == steps;
                            c.set(ix, iy, if edge { shade(cb.color_top, -28) } else { shade(cb.color_top, 18) });
                        }
                    }
                }
                // Right face (+X)
                {
                    let x = cb.to[0];
                    let y = cb.from[1] + (cb.to[1] - cb.from[1]) * fu;
                    let z = cb.from[2] + (cb.to[2] - cb.from[2]) * fv;
                    let (px, py, d) = project(x - 8.0, y, z - 8.0);
                    let ix = px as i32; let iy = py as i32;
                    if ix >= 0 && iy >= 0 && (ix as usize) < size && (iy as usize) < size {
                        let idx = iy as usize * size + ix as usize;
                        if d > zbuf[idx] {
                            zbuf[idx] = d;
                            let edge = u == 0 || u == steps || v == 0 || v == steps;
                            c.set(ix, iy, if edge { shade(cb.color_side, -35) } else { shade(cb.color_side, -12) });
                        }
                    }
                }
                // Left face (+Z)
                {
                    let x = cb.from[0] + (cb.to[0] - cb.from[0]) * fu;
                    let y = cb.from[1] + (cb.to[1] - cb.from[1]) * fv;
                    let z = cb.to[2];
                    let (px, py, d) = project(x - 8.0, y, z - 8.0);
                    let ix = px as i32; let iy = py as i32;
                    if ix >= 0 && iy >= 0 && (ix as usize) < size && (iy as usize) < size {
                        let idx = iy as usize * size + ix as usize;
                        if d > zbuf[idx] {
                            zbuf[idx] = d;
                            let edge = u == 0 || u == steps || v == 0 || v == steps;
                            c.set(ix, iy, if edge { shade(cb.color_side, -45) } else { shade(cb.color_side, -26) });
                        }
                    }
                }
            }
        }
    }
    c
}

fn blit_scaled(dst: &mut Canvas, src: &Canvas, ox: usize, oy: usize, scale: usize) {
    for y in 0..src.h {
        for x in 0..src.w {
            let p = src.px[y * src.w + x];
            if p[3] == 0 { continue; }
            for dy in 0..scale {
                for dx in 0..scale {
                    dst.set((ox + x * scale + dx) as i32, (oy + y * scale + dy) as i32, p);
                }
            }
        }
    }
}


fn gen_axe(head: [u8; 4], hi: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for i in 0..10 { c.set(3 + i, 12 - i, WOOD_HANDLE); }
    for &(x, y) in &[(7,2),(8,2),(9,2),(10,2),(11,3),(12,4),(12,5),(11,6),(10,6),(9,5),(8,4),(8,3)] {
        c.set(x, y, head);
    }
    for &(x, y) in &[(8,2),(9,2),(10,2),(11,3),(12,4)] { c.set(x, y, hi); }
    c.outline(DARK_OUTLINE);
    c
}

fn gen_spear(tip: [u8; 4], hi: [u8; 4], shaft: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for i in 0..10 { c.set(2 + i, 13 - i, shaft); }
    for &(x, y) in &[(11,4),(12,3),(13,2),(14,1),(12,4),(11,3),(13,3)] { c.set(x, y, tip); }
    c.set(13, 2, hi); c.set(14, 1, [255, 255, 255, 255]);
    c.set(10, 5, BRASS_MAIN);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_hammer(head: [u8; 4], hi: [u8; 4], shaft: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    for i in 0..9 { c.set(2 + i, 13 - i, shaft); }
    c.rect(7, 2, 6, 5, head);
    c.rect(8, 2, 4, 2, hi);
    c.rect(9, 4, 2, 2, BRASS_MAIN);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_lantern_item(glow: [u8; 4], frame: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    c.rect(6, 2, 4, 2, frame);
    c.rect(4, 4, 8, 9, frame);
    c.rect(5, 5, 6, 7, glow);
    c.rect(6, 6, 4, 5, [245, 255, 255, 255]);
    c.rect(5, 13, 6, 1, frame);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_food_jerky() -> Canvas {
    let mut c = Canvas::new(16, 16);
    c.rect(3, 5, 10, 6, [142, 54, 42, 255]);
    c.rect(4, 6, 8, 4, [176, 72, 52, 255]);
    c.rect(5, 7, 2, 2, [238, 198, 138, 255]);
    c.rect(9, 7, 2, 2, [238, 198, 138, 255]);
    c.outline(DARK_OUTLINE);
    c
}

fn gen_leather(main: [u8; 4], hi: [u8; 4]) -> Canvas {
    let mut c = Canvas::new(16, 16);
    c.rect(4, 3, 8, 10, main);
    c.rect(3, 4, 10, 8, main);
    c.rect(5, 4, 6, 2, hi);
    c.rect(6, 7, 4, 4, shade(main, -22));
    c.outline(DARK_OUTLINE);
    c
}

fn main() {
    let base = "/working_dir/c_e66585bba2326ba7/mc_workspace/aether-ash-suite";
    let mut atlas_entries: Vec<(String, Canvas)> = Vec::new();

    let mut save_tex = |module: &str, ns: &str, cat: &str, name: &str, canvas: Canvas| {
        let p = format!("{}/{}/src/main/resources/assets/{}/textures/{}/{}.png", base, module, ns, cat, name);
        canvas.save(&p);
        if canvas.w == 16 && canvas.h == 16 {
            atlas_entries.push((format!("{}:{}", ns, name), canvas));
        }
    };

    // ---------------- MOD 1: aether_core ----------------
    save_tex("aether-core", "aether_core", "block", "aetherium_ore", gen_ore_block(ASH_STONE, AETHER_MAIN, AETHER_GLOW, 11));
    save_tex("aether-core", "aether_core", "block", "deepslate_aetherium_ore", gen_ore_block(DEEPSLATE, AETHER_MAIN, AETHER_GLOW, 12));
    save_tex("aether-core", "aether_core", "block", "cindersteel_block", gen_metal_block(CINDER_MAIN, CINDER_GLOW, CINDER_DARK, 13));
    save_tex("aether-core", "aether_core", "block", "aetherium_block", gen_metal_block(AETHER_MAIN, AETHER_GLOW, AETHER_DARK, 14));
    save_tex("aether-core", "aether_core", "block", "runic_brass_block", gen_metal_block(BRASS_MAIN, BRASS_HI, BRASS_DARK, 15));

    save_tex("aether-core", "aether_core", "item", "aether_codex", gen_book(OBSIDIAN, BRASS_MAIN, AETHER_GLOW));
    save_tex("aether-core", "aether_core", "item", "raw_aetherium", gen_shard(AETHER_MAIN, AETHER_GLOW, AETHER_DARK));
    save_tex("aether-core", "aether_core", "item", "aetherium_ingot", gen_ingot(AETHER_MAIN, AETHER_GLOW, AETHER_DARK));
    save_tex("aether-core", "aether_core", "item", "cindersteel_ingot", gen_ingot(CINDER_MAIN, CINDER_GLOW, CINDER_DARK));
    save_tex("aether-core", "aether_core", "item", "runic_brass_ingot", gen_ingot(BRASS_MAIN, BRASS_HI, BRASS_DARK));
    save_tex("aether-core", "aether_core", "item", "aether_dust", gen_dust(AETHER_MAIN, AETHER_GLOW, 21));
    save_tex("aether-core", "aether_core", "item", "crimson_shard", gen_shard(CRIMSON_MAIN, CRIMSON_HI, CINDER_DARK));
    save_tex("aether-core", "aether_core", "item", "voidglass_shard", gen_shard(VOID_MAIN, VOID_HI, OBSIDIAN));
    save_tex("aether-core", "aether_core", "item", "aether_cell", gen_gadget("cell"));
    save_tex("aether-core", "aether_core", "item", "cindersteel_sword", gen_sword(CINDER_MAIN, CINDER_GLOW, BRASS_MAIN));
    save_tex("aether-core", "aether_core", "item", "cindersteel_pickaxe", gen_pickaxe(CINDER_MAIN, CINDER_GLOW));
    save_tex("aether-core", "aether_core", "item", "aetherium_sword", gen_sword(AETHER_MAIN, AETHER_GLOW, BRASS_HI));
    save_tex("aether-core", "aether_core", "item", "aetherium_pickaxe", gen_pickaxe(AETHER_MAIN, AETHER_GLOW));

    // ---------------- MOD 2: wilds_peril ----------------
    save_tex("wilds-peril", "wilds_peril", "item", "shadow_sinew", gen_dust(VOID_MAIN, ASH_STONE, 31));
    save_tex("wilds-peril", "wilds_peril", "item", "cinder_core", gen_core_orb(CINDER_MAIN, CINDER_GLOW));
    save_tex("wilds-peril", "wilds_peril", "item", "venomous_gland", gen_core_orb(BLIGHT_MAIN, BLIGHT_HI));
    save_tex("wilds-peril", "wilds_peril", "item", "respirator_helmet", gen_armor_icon("helmet", BRASS_MAIN, BRASS_HI, BLIGHT_HI));
    save_tex("wilds-peril", "wilds_peril", "item", "frostweave_cloak", gen_armor_icon("chestplate", FROST_MAIN, AETHER_GLOW, AETHER_DARK));
    save_tex("wilds-peril", "wilds_peril", "item", "cindersteel_helmet", gen_armor_icon("helmet", CINDER_MAIN, CINDER_GLOW, OBSIDIAN));
    save_tex("wilds-peril", "wilds_peril", "item", "cindersteel_chestplate", gen_armor_icon("chestplate", CINDER_MAIN, CINDER_GLOW, BRASS_MAIN));
    save_tex("wilds-peril", "wilds_peril", "item", "cindersteel_leggings", gen_armor_icon("leggings", CINDER_MAIN, CINDER_GLOW, OBSIDIAN));
    save_tex("wilds-peril", "wilds_peril", "item", "cindersteel_boots", gen_armor_icon("boots", CINDER_MAIN, CINDER_GLOW, BRASS_MAIN));
    save_tex("wilds-peril", "wilds_peril", "item", "purifying_talisman", gen_core_orb(BRASS_MAIN, AETHER_GLOW));
    save_tex("wilds-peril", "wilds_peril", "item", "bleed_bandage", gen_gadget("bandage"));
    save_tex("wilds-peril", "wilds_peril", "item", "aether_flask", gen_flask(AETHER_MAIN, AETHER_GLOW));

    save_tex("wilds-peril", "wilds_peril", "models/armor", "cindersteel_layer_1", gen_armor_layer(CINDER_MAIN, CINDER_GLOW, BRASS_MAIN));
    save_tex("wilds-peril", "wilds_peril", "models/armor", "cindersteel_layer_2", gen_armor_layer(CINDER_DARK, CINDER_MAIN, BRASS_DARK));
    save_tex("wilds-peril", "wilds_peril", "models/armor", "respirator_layer_1", gen_armor_layer(BRASS_MAIN, BRASS_HI, BLIGHT_HI));
    save_tex("wilds-peril", "wilds_peril", "models/armor", "frostweave_layer_1", gen_armor_layer(FROST_MAIN, AETHER_GLOW, AETHER_DARK));
    save_tex("wilds-peril", "wilds_peril", "entity", "ash_stalker", gen_mob_skin(OBSIDIAN, VOID_MAIN, CRIMSON_HI, 41));
    save_tex("wilds-peril", "wilds_peril", "entity", "cinder_golem", gen_mob_skin(CINDER_DARK, CINDER_MAIN, CINDER_GLOW, 42));
    save_tex("wilds-peril", "wilds_peril", "entity", "blight_weaver", gen_mob_skin([36, 62, 42, 255], BLIGHT_MAIN, BLIGHT_HI, 43));

    // ---------------- MOD 3: arcane_forge ----------------
    save_tex("arcane-forge", "arcane_forge", "block", "runic_altar_top", gen_runic_altar_top());
    save_tex("arcane-forge", "arcane_forge", "block", "runic_altar_side", gen_metal_block(OBSIDIAN, VOID_MAIN, DARK_OUTLINE, 51));
    save_tex("arcane-forge", "arcane_forge", "block", "arcane_pedestal_top", gen_metal_block(BRASS_MAIN, BRASS_HI, BRASS_DARK, 52));
    save_tex("arcane-forge", "arcane_forge", "block", "arcane_pedestal_side", gen_stone_base(OBSIDIAN, 53));

    save_tex("arcane-forge", "arcane_forge", "item", "arcane_wand", gen_staff(AETHER_MAIN, AETHER_GLOW, WOOD_HANDLE));
    save_tex("arcane-forge", "arcane_forge", "item", "gravity_staff", gen_staff(VOID_MAIN, VOID_HI, OBSIDIAN));
    save_tex("arcane-forge", "arcane_forge", "item", "chronos_blink_relic", gen_core_orb(AETHER_DARK, AETHER_GLOW));
    save_tex("arcane-forge", "arcane_forge", "item", "aegis_ward_totem", gen_gadget("shield"));
    save_tex("arcane-forge", "arcane_forge", "item", "ember_lance_grimoire", gen_book(CINDER_DARK, CINDER_GLOW, CRIMSON_HI));
    save_tex("arcane-forge", "arcane_forge", "item", "runic_catalyst", gen_core_orb(VOID_MAIN, AETHER_GLOW));
    save_tex("arcane-forge", "arcane_forge", "item", "aether_focus", gen_shard(AETHER_GLOW, VOID_HI, AETHER_DARK));

    // ---------------- MOD 4: aether_tech ----------------
    save_tex("aether-tech", "aether_tech", "block", "machine_side", gen_machine_frame(AETHER_DARK, AETHER_MAIN, false, false, 61));
    save_tex("aether-tech", "aether_tech", "block", "aether_dynamo_front", gen_machine_frame(CINDER_MAIN, CINDER_GLOW, true, true, 62));
    save_tex("aether-tech", "aether_tech", "block", "arcane_crusher_front", gen_machine_frame(BRASS_MAIN, AETHER_GLOW, true, false, 63));
    save_tex("aether-tech", "aether_tech", "block", "alloy_smelter_front", gen_machine_frame(CRIMSON_MAIN, CINDER_GLOW, true, true, 64));
    save_tex("aether-tech", "aether_tech", "block", "aether_turret_head", gen_metal_block(AETHER_DARK, AETHER_GLOW, OBSIDIAN, 65));
    save_tex("aether-tech", "aether_tech", "block", "aether_conduit_core", gen_metal_block(BRASS_MAIN, AETHER_GLOW, OBSIDIAN, 66));

    save_tex("aether-tech", "aether_tech", "item", "crushed_iron", gen_dust([196, 198, 206, 255], [240, 242, 248, 255], 71));
    save_tex("aether-tech", "aether_tech", "item", "crushed_gold", gen_dust(BRASS_MAIN, BRASS_HI, 72));
    save_tex("aether-tech", "aether_tech", "item", "crushed_copper", gen_dust(CINDER_MAIN, CINDER_GLOW, 73));
    save_tex("aether-tech", "aether_tech", "item", "crushed_aetherium", gen_dust(AETHER_MAIN, AETHER_GLOW, 74));
    save_tex("aether-tech", "aether_tech", "item", "tech_frame", gen_gadget("frame"));
    save_tex("aether-tech", "aether_tech", "item", "arcane_coil", gen_core_orb(BRASS_MAIN, CINDER_GLOW));
    save_tex("aether-tech", "aether_tech", "item", "grappling_hook", gen_gadget("grapple"));
    save_tex("aether-tech", "aether_tech", "item", "aether_thruster_pack", gen_armor_icon("chestplate", BRASS_MAIN, AETHER_GLOW, AETHER_MAIN));
    save_tex("aether-tech", "aether_tech", "item", "ore_scanner", gen_gadget("scanner"));
    save_tex("aether-tech", "aether_tech", "item", "pulse_crossbow", gen_gadget("crossbow"));

    save_tex("aether-tech", "aether_tech", "models/armor", "thruster_layer_1", gen_armor_layer(BRASS_MAIN, AETHER_GLOW, OBSIDIAN));
    save_tex("aether-tech", "aether_tech", "gui", "machine_gui", gen_machine_gui(AETHER_MAIN));

    // ---------------- MOD 5: relic_ruin ----------------
    save_tex("relic-ruin", "relic_ruin", "block", "ruin_stone_bricks", gen_stone_base(ASH_STONE, 81));
    save_tex("relic-ruin", "relic_ruin", "block", "boss_summon_altar_top", gen_boss_altar_top());
    save_tex("relic-ruin", "relic_ruin", "block", "boss_summon_altar_side", gen_metal_block(OBSIDIAN, CRIMSON_MAIN, DARK_OUTLINE, 82));

    save_tex("relic-ruin", "relic_ruin", "item", "cinder_heart", gen_core_orb(CRIMSON_MAIN, CINDER_GLOW));
    save_tex("relic-ruin", "relic_ruin", "item", "warden_core", gen_core_orb(CINDER_GLOW, [255, 240, 180, 255]));
    save_tex("relic-ruin", "relic_ruin", "item", "aether_crown", gen_gadget("crown"));
    save_tex("relic-ruin", "relic_ruin", "item", "sovereign_heart", gen_core_orb(VOID_MAIN, AETHER_GLOW));
    save_tex("relic-ruin", "relic_ruin", "item", "aetherblade", gen_sword(VOID_HI, AETHER_GLOW, BRASS_HI));
    save_tex("relic-ruin", "relic_ruin", "item", "sovereign_aegis", gen_gadget("shield"));
    save_tex("relic-ruin", "relic_ruin", "item", "aetherium_helmet", gen_armor_icon("helmet", AETHER_MAIN, AETHER_GLOW, VOID_HI));
    save_tex("relic-ruin", "relic_ruin", "item", "aetherium_chestplate", gen_armor_icon("chestplate", AETHER_MAIN, AETHER_GLOW, BRASS_HI));
    save_tex("relic-ruin", "relic_ruin", "item", "aetherium_leggings", gen_armor_icon("leggings", AETHER_MAIN, AETHER_GLOW, VOID_HI));
    save_tex("relic-ruin", "relic_ruin", "item", "aetherium_boots", gen_armor_icon("boots", AETHER_MAIN, AETHER_GLOW, BRASS_HI));

    save_tex("relic-ruin", "relic_ruin", "models/armor", "aetherium_layer_1", gen_armor_layer(AETHER_MAIN, AETHER_GLOW, VOID_HI));
    save_tex("relic-ruin", "relic_ruin", "models/armor", "aetherium_layer_2", gen_armor_layer(AETHER_DARK, AETHER_MAIN, VOID_MAIN));
    save_tex("relic-ruin", "relic_ruin", "entity", "cinder_warden", gen_mob_skin(CINDER_DARK, CRIMSON_MAIN, CINDER_GLOW, 91));
    save_tex("relic-ruin", "relic_ruin", "entity", "sovereign_ash_aether", gen_mob_skin(OBSIDIAN, VOID_MAIN, AETHER_GLOW, 92));

    
    // ---------------- v2.0.0 EXPANSION TEXTURES ----------------
    // aether_core v2.0
    save_tex("aether-core", "aether_core", "block", "aether_lantern", gen_machine_frame(AETHER_MAIN, AETHER_GLOW, true, true, 101));
    save_tex("aether-core", "aether_core", "block", "ash_brick_block", gen_stone_base([62, 60, 72, 255], 102));
    save_tex("aether-core", "aether_core", "item", "ash_iron_ingot", gen_ingot([132, 136, 148, 255], [202, 206, 218, 255], [68, 70, 80, 255]));
    save_tex("aether-core", "aether_core", "item", "tempered_copper_ingot", gen_ingot([214, 118, 62, 255], [250, 178, 112, 255], [132, 64, 32, 255]));
    save_tex("aether-core", "aether_core", "item", "arcane_amber", gen_core_orb([218, 132, 26, 255], [255, 224, 108, 255]));
    save_tex("aether-core", "aether_core", "item", "hardened_leather", gen_leather([118, 72, 46, 255], [166, 112, 74, 255]));
    save_tex("aether-core", "aether_core", "item", "aether_shard", gen_shard(AETHER_MAIN, AETHER_GLOW, AETHER_DARK));
    save_tex("aether-core", "aether_core", "item", "copper_greataxe", gen_axe([214, 118, 62, 255], [250, 178, 112, 255]));
    save_tex("aether-core", "aether_core", "item", "ash_iron_spear", gen_spear([162, 168, 182, 255], [228, 232, 242, 255], WOOD_HANDLE));
    save_tex("aether-core", "aether_core", "item", "ash_iron_hammer", gen_hammer([132, 136, 148, 255], [202, 206, 218, 255], WOOD_HANDLE));
    save_tex("aether-core", "aether_core", "item", "explorer_lantern", gen_lantern_item(AETHER_GLOW, BRASS_MAIN));
    save_tex("aether-core", "aether_core", "item", "amber_spellblade", gen_sword([234, 152, 38, 255], [255, 236, 132, 255], OBSIDIAN));
    save_tex("aether-core", "aether_core", "item", "cindersteel_halberd", gen_spear(CINDER_MAIN, CINDER_GLOW, OBSIDIAN));
    save_tex("aether-core", "aether_core", "item", "cindersteel_greathammer", gen_hammer(CINDER_MAIN, CINDER_GLOW, OBSIDIAN));

    // wilds_peril v2.0 (Explorer armor + rations)
    save_tex("wilds-peril", "wilds_peril", "item", "explorer_hood", gen_armor_icon("helmet", [118, 72, 46, 255], [166, 112, 74, 255], BRASS_MAIN));
    save_tex("wilds-peril", "wilds_peril", "item", "explorer_tunic", gen_armor_icon("chestplate", [118, 72, 46, 255], [166, 112, 74, 255], [214, 118, 62, 255]));
    save_tex("wilds-peril", "wilds_peril", "item", "explorer_trousers", gen_armor_icon("leggings", [98, 62, 42, 255], [146, 98, 66, 255], BRASS_MAIN));
    save_tex("wilds-peril", "wilds_peril", "item", "explorer_boots", gen_armor_icon("boots", [98, 62, 42, 255], [146, 98, 66, 255], [214, 118, 62, 255]));
    save_tex("wilds-peril", "wilds_peril", "models/armor", "explorer_layer_1", gen_armor_layer([118, 72, 46, 255], [166, 112, 74, 255], BRASS_MAIN));
    save_tex("wilds-peril", "wilds_peril", "models/armor", "explorer_layer_2", gen_armor_layer([92, 56, 38, 255], [136, 92, 62, 255], BRASS_DARK));
    save_tex("wilds-peril", "wilds_peril", "item", "spiced_jerky", gen_food_jerky());
    save_tex("wilds-peril", "wilds_peril", "item", "amber_tonic", gen_flask([236, 158, 36, 255], [255, 234, 128, 255]));

    // aether_tech v2.0 (Repair Pedestal)
    save_tex("aether-tech", "aether_tech", "block", "repair_pedestal_top", gen_metal_block(AETHER_DARK, AETHER_GLOW, BRASS_DARK, 108));

    // relic_ruin v2.0 (3 Friendly NPC Skins!)
    save_tex("relic-ruin", "relic_ruin", "entity", "wandering_artificer", gen_mob_skin([78, 56, 44, 255], BRASS_MAIN, AETHER_GLOW, 111));
    save_tex("relic-ruin", "relic_ruin", "entity", "frontier_ranger", gen_mob_skin([46, 86, 52, 255], [132, 86, 48, 255], [244, 224, 168, 255], 112));
    save_tex("relic-ruin", "relic_ruin", "entity", "arcane_scholar", gen_mob_skin([48, 42, 92, 255], VOID_HI, AETHER_GLOW, 113));

    // ---------------- 3D Cuboid Block Models ----------------
    let runic_altar_cubes = vec![
        Cuboid { from: [1.0, 0.0, 1.0], to: [15.0, 4.0, 15.0], tex_top: "arcane_forge:block/runic_altar_side".into(), tex_side: "arcane_forge:block/runic_altar_side".into(), color_top: OBSIDIAN, color_side: OBSIDIAN },
        Cuboid { from: [3.0, 4.0, 3.0], to: [13.0, 10.0, 13.0], tex_top: "arcane_forge:block/runic_altar_side".into(), tex_side: "arcane_forge:block/runic_altar_side".into(), color_top: VOID_MAIN, color_side: OBSIDIAN },
        Cuboid { from: [1.0, 10.0, 1.0], to: [15.0, 13.0, 15.0], tex_top: "arcane_forge:block/runic_altar_top".into(), tex_side: "arcane_forge:block/runic_altar_side".into(), color_top: AETHER_MAIN, color_side: VOID_MAIN },
        Cuboid { from: [6.0, 13.5, 6.0], to: [10.0, 16.0, 10.0], tex_top: "arcane_forge:block/runic_altar_top".into(), tex_side: "arcane_forge:block/runic_altar_top".into(), color_top: AETHER_GLOW, color_side: AETHER_MAIN },
    ];
    write_cuboid_mc_json(&format!("{}/arcane-forge/src/main/resources/assets/arcane_forge/models/block/runic_altar.json", base), "arcane_forge:block/runic_altar_side", &runic_altar_cubes);

    let pedestal_cubes = vec![
        Cuboid { from: [2.0, 0.0, 2.0], to: [14.0, 3.0, 14.0], tex_top: "arcane_forge:block/arcane_pedestal_side".into(), tex_side: "arcane_forge:block/arcane_pedestal_side".into(), color_top: OBSIDIAN, color_side: OBSIDIAN },
        Cuboid { from: [5.0, 3.0, 5.0], to: [11.0, 11.0, 11.0], tex_top: "arcane_forge:block/arcane_pedestal_side".into(), tex_side: "arcane_forge:block/arcane_pedestal_side".into(), color_top: ASH_STONE, color_side: OBSIDIAN },
        Cuboid { from: [3.0, 11.0, 3.0], to: [13.0, 14.0, 13.0], tex_top: "arcane_forge:block/arcane_pedestal_top".into(), tex_side: "arcane_forge:block/arcane_pedestal_top".into(), color_top: BRASS_HI, color_side: BRASS_MAIN },
    ];
    write_cuboid_mc_json(&format!("{}/arcane-forge/src/main/resources/assets/arcane_forge/models/block/arcane_pedestal.json", base), "arcane_forge:block/arcane_pedestal_side", &pedestal_cubes);

    let turret_cubes = vec![
        Cuboid { from: [2.0, 0.0, 2.0], to: [14.0, 3.0, 14.0], tex_top: "aether_tech:block/machine_side".into(), tex_side: "aether_tech:block/machine_side".into(), color_top: OBSIDIAN, color_side: OBSIDIAN },
        Cuboid { from: [6.0, 3.0, 6.0], to: [10.0, 9.0, 10.0], tex_top: "aether_tech:block/aether_conduit_core".into(), tex_side: "aether_tech:block/aether_conduit_core".into(), color_top: BRASS_MAIN, color_side: BRASS_DARK },
        Cuboid { from: [4.0, 9.0, 4.0], to: [12.0, 15.0, 12.0], tex_top: "aether_tech:block/aether_turret_head".into(), tex_side: "aether_tech:block/aether_turret_head".into(), color_top: AETHER_MAIN, color_side: AETHER_DARK },
        Cuboid { from: [6.5, 10.5, 0.0], to: [9.5, 13.5, 5.0], tex_top: "aether_tech:block/aether_conduit_core".into(), tex_side: "aether_tech:block/aether_conduit_core".into(), color_top: AETHER_GLOW, color_side: BRASS_HI },
    ];
    write_cuboid_mc_json(&format!("{}/aether-tech/src/main/resources/assets/aether_tech/models/block/aether_turret.json", base), "aether_tech:block/machine_side", &turret_cubes);

    let conduit_cubes = vec![
        Cuboid { from: [5.0, 5.0, 5.0], to: [11.0, 11.0, 11.0], tex_top: "aether_tech:block/aether_conduit_core".into(), tex_side: "aether_tech:block/aether_conduit_core".into(), color_top: BRASS_HI, color_side: AETHER_MAIN },
        Cuboid { from: [6.5, 6.5, 0.0], to: [9.5, 9.5, 16.0], tex_top: "aether_tech:block/aether_conduit_core".into(), tex_side: "aether_tech:block/aether_conduit_core".into(), color_top: AETHER_MAIN, color_side: BRASS_MAIN },
        Cuboid { from: [0.0, 6.5, 6.5], to: [16.0, 9.5, 9.5], tex_top: "aether_tech:block/aether_conduit_core".into(), tex_side: "aether_tech:block/aether_conduit_core".into(), color_top: AETHER_MAIN, color_side: BRASS_MAIN },
    ];
    write_cuboid_mc_json(&format!("{}/aether-tech/src/main/resources/assets/aether_tech/models/block/aether_conduit.json", base), "aether_tech:block/aether_conduit_core", &conduit_cubes);

    let boss_altar_cubes = vec![
        Cuboid { from: [0.0, 0.0, 0.0], to: [16.0, 5.0, 16.0], tex_top: "relic_ruin:block/boss_summon_altar_side".into(), tex_side: "relic_ruin:block/boss_summon_altar_side".into(), color_top: OBSIDIAN, color_side: OBSIDIAN },
        Cuboid { from: [2.0, 5.0, 2.0], to: [14.0, 12.0, 14.0], tex_top: "relic_ruin:block/boss_summon_altar_top".into(), tex_side: "relic_ruin:block/boss_summon_altar_side".into(), color_top: CRIMSON_MAIN, color_side: CINDER_DARK },
        Cuboid { from: [1.0, 12.0, 1.0], to: [4.0, 16.0, 4.0], tex_top: "relic_ruin:block/boss_summon_altar_side".into(), tex_side: "relic_ruin:block/boss_summon_altar_side".into(), color_top: CRIMSON_HI, color_side: OBSIDIAN },
        Cuboid { from: [12.0, 12.0, 1.0], to: [15.0, 16.0, 4.0], tex_top: "relic_ruin:block/boss_summon_altar_side".into(), tex_side: "relic_ruin:block/boss_summon_altar_side".into(), color_top: CRIMSON_HI, color_side: OBSIDIAN },
        Cuboid { from: [1.0, 12.0, 12.0], to: [4.0, 16.0, 15.0], tex_top: "relic_ruin:block/boss_summon_altar_side".into(), tex_side: "relic_ruin:block/boss_summon_altar_side".into(), color_top: CRIMSON_HI, color_side: OBSIDIAN },
        Cuboid { from: [12.0, 12.0, 12.0], to: [15.0, 16.0, 15.0], tex_top: "relic_ruin:block/boss_summon_altar_side".into(), tex_side: "relic_ruin:block/boss_summon_altar_side".into(), color_top: CRIMSON_HI, color_side: OBSIDIAN },
    ];
    write_cuboid_mc_json(&format!("{}/relic-ruin/src/main/resources/assets/relic_ruin/models/block/boss_summon_altar.json", base), "relic_ruin:block/boss_summon_altar_side", &boss_altar_cubes);

    // ---------------- Render QA Preview Sheets ----------------
    let cols = 10usize;
    let rows = (atlas_entries.len() + cols - 1) / cols;
    let cell = 64usize;
    let mut atlas = Canvas::new(cols * cell, rows * cell);
    atlas.fill([22, 22, 30, 255]);
    for (i, (_name, cv)) in atlas_entries.iter().enumerate() {
        let gx = (i % cols) * cell;
        let gy = (i / cols) * cell;
        atlas.rect(gx as i32 + 2, gy as i32 + 2, cell as i32 - 4, cell as i32 - 4, [34, 34, 46, 255]);
        blit_scaled(&mut atlas, cv, gx + 8, gy + 8, 3);
    }
    atlas.save("/working_dir/c_e66585bba2326ba7/artifacts/file_generation/ttl=63d/intermediate/textures_atlas_preview.png");

    // 3D Isometric Preview Strip for all 5 custom 3D models
    let models_3d = vec![runic_altar_cubes, pedestal_cubes, turret_cubes, conduit_cubes, boss_altar_cubes];
    let msize = 160usize;
    let mut strip = Canvas::new(models_3d.len() * msize, msize);
    for (i, m) in models_3d.iter().enumerate() {
        let rendered = render_iso_model(m, msize);
        blit_scaled(&mut strip, &rendered, i * msize, 0, 1);
    }
    strip.save("/working_dir/c_e66585bba2326ba7/artifacts/file_generation/ttl=63d/intermediate/models_3d_preview.png");

    println!("VOXCRAFT_RS_OK: generated {} 16x16 textures + 5 custom 3D models + armor/entity/GUI sheets!", atlas_entries.len());
}
