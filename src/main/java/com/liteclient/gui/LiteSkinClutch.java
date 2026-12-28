package com.liteclient.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.concurrent.ThreadLocalRandom;

public final class LiteSkinClutch {
    public enum Type {
        WATER("Water Bucket Clutch!", 0xFF38BDF8, 0),
        COBWEB("Cobweb Clutch!", 0xFFE5E7EB, 1),
        BED("Bed Bounce Clutch!", 0xFFEF4444, 2),
        HAY("Hay Bale Clutch!", 0xFFEAB308, 3),
        VINE("Vine Clutch!", 0xFF22C55E, 1),
        LADDER("Oak Plank + Ladder Clutch!", 0xFFC08457, 4),
        SLIME("Slime Block Clutch!", 0xFF4ADE80, 2),
        BOAT("Boat Clutch!", 0xFFB4814B, 4),
        POWDER_SNOW("Powder Snow Clutch!", 0xFFE0F2FE, 0),
        SCAFFOLD("Scaffolding Clutch!", 0xFFD9B26F, 2),
        HONEY("Honey Block Clutch!", 0xFFF59E0B, 2),
        PEARL("Ender Pearl Clutch!", 0xFFA855F7, 5),
        WIND("Wind Charge Clutch!", 0xFF7DD3FC, 5),
        TWISTING("Twisting Vine Clutch!", 0xFF14B8A6, 1);

        final String label;
        final int color;
        final int toolKind; // 0=bucket, 1=sword, 2=pickaxe, 3=hoe, 4=axe, 5=none
        Type(String l, int c, int tk) { this.label = l; this.color = c; this.toolKind = tk; }
    }

    private static final Type[] TYPES = Type.values();
    private static final int IDLE = 0, DRAG = 1, FALL = 2, PLACE = 3, BREAK = 4, RETURN = 5;
    private static final int MAX_P = 48;

    private static ItemStack iWater, iBucket, iWeb, iSword, iBed, iHay, iHoe, iVine, iPlank, iLadder, iAxe, iSlime, iBoat, iSnow, iScaff, iHoney, iPearl, iWind, iTwist, iPick;

    private int state = IDLE;
    private Type type = Type.WATER;
    private float curX, curY, baseX, baseY, grabOffX, grabOffY, vx, vy, stateTime, badgeTimer;
    private float placedX, placedY, projX, projY, projVx, projVy;
    private boolean showPlaced = false, showWall = false, showTool = false, showProj = false;
    private int lastIdx = -1;

    private final float[] px = new float[MAX_P], py = new float[MAX_P], pvx = new float[MAX_P], pvy = new float[MAX_P];
    private final float[] pLife = new float[MAX_P], pMax = new float[MAX_P], pSize = new float[MAX_P];
    private final int[] pCol = new int[MAX_P];

    private static void ensureItems() {
        if (iWater != null) return;
        iWater = new ItemStack(Items.WATER_BUCKET); iBucket = new ItemStack(Items.BUCKET);
        iWeb = new ItemStack(Items.COBWEB); iSword = new ItemStack(Items.DIAMOND_SWORD);
        iBed = new ItemStack(Items.RED_BED); iHay = new ItemStack(Items.HAY_BLOCK);
        iHoe = new ItemStack(Items.IRON_HOE); iVine = new ItemStack(Items.VINE);
        iPlank = new ItemStack(Items.OAK_PLANKS); iLadder = new ItemStack(Items.LADDER);
        iAxe = new ItemStack(Items.DIAMOND_AXE); iSlime = new ItemStack(Items.SLIME_BLOCK);
        iBoat = new ItemStack(Items.OAK_BOAT); iSnow = new ItemStack(Items.POWDER_SNOW_BUCKET);
        iScaff = new ItemStack(Items.SCAFFOLDING); iHoney = new ItemStack(Items.HONEY_BLOCK);
        iPearl = new ItemStack(Items.ENDER_PEARL); iWind = new ItemStack(Items.WIND_CHARGE);
        iTwist = new ItemStack(Items.TWISTING_VINES); iPick = new ItemStack(Items.DIAMOND_PICKAXE);
    }

    public boolean isBusy() { return this.state != IDLE; }
    public boolean isDragging() { return this.state == DRAG; }
    public float getCurX() { return this.curX; }
    public float getCurY() { return this.curY; }

    public void setBase(float bx, float by) {
        this.baseX = bx; this.baseY = by;
        if (this.state == IDLE) { this.curX = bx; this.curY = by; }
    }

    public void startGrab(double mx, double my, float bx, float by) {
        this.baseX = bx; this.baseY = by;
        if (this.state == IDLE) { this.curX = bx; this.curY = by; }
        this.grabOffX = (float) mx - this.curX;
        this.grabOffY = (float) my - this.curY;
        this.state = DRAG; this.vx = 0; this.vy = 0;
        this.showPlaced = false; this.showWall = false; this.showTool = false; this.showProj = false;
    }

    public void drag(double mx, double my, int screenW, int screenH, int w, int h) {
        if (this.state != DRAG) return;
        float nx = Math.max(4, Math.min(screenW - w - 4, (float) mx - this.grabOffX));
        float ny = Math.max(4, Math.min(screenH - h - 4, (float) my - this.grabOffY));
        this.vx = (nx - this.curX) * 14.0f;
        this.curX = nx; this.curY = ny;
    }

    public void release(float groundY) {
        if (this.state != DRAG) return;
        pickRandomType();
        if (this.curY > groundY - 36) this.vy = -170.0f; // cute hop if dropped low
        else this.vy = 20.0f;
        this.state = FALL; this.stateTime = 0.0f;
        this.showPlaced = false; this.showWall = false; this.showTool = false; this.showProj = false;
    }

    public void triggerDemo(float bx, float by) {
        this.baseX = bx; this.baseY = by;
        this.curX = bx; this.curY = Math.max(12, by - 78);
        this.vx = 0; this.vy = 15;
        pickRandomType();
        this.state = FALL; this.stateTime = 0.0f;
        this.showPlaced = false; this.showWall = false; this.showTool = false; this.showProj = false;
    }

    private void pickRandomType() {
        int idx = ThreadLocalRandom.current().nextInt(TYPES.length);
        if (idx == this.lastIdx) idx = (idx + 1) % TYPES.length;
        this.lastIdx = idx;
        this.type = TYPES[idx];
    }

    public void update(float dt, float groundY, int w, int h) {
        updateParticles(dt);
        if (this.badgeTimer > 0) this.badgeTimer -= dt;
        if (this.state == IDLE || this.state == DRAG) return;
        this.stateTime += dt;

        if (this.state == FALL) {
            this.vy += 680.0f * dt;
            this.curX += this.vx * dt;
            this.vx *= (float) Math.pow(0.25, dt);
            this.curY += this.vy * dt;

            if (this.curY >= groundY - 26 && this.vy > 0) {
                this.placedX = this.curX + w * 0.5f - 8;
                this.placedY = groundY + h - 18;
                this.state = PLACE; this.stateTime = 0.0f;
                this.badgeTimer = 2.6f;
                if (this.type == Type.LADDER) { this.showWall = true; this.showPlaced = true; }
                else if (this.type == Type.PEARL || this.type == Type.WIND) {
                    this.showProj = true; this.projX = this.curX + w * 0.5f; this.projY = this.curY + h * 0.55f;
                    this.projVx = this.type == Type.PEARL ? (this.baseX - this.curX) * 2.2f : 0;
                    this.projVy = this.type == Type.PEARL ? -190 : 280;
                } else {
                    this.showPlaced = true;
                }
                burst(this.curX + w * 0.5f, groundY + h - 14, this.type.color, 18, 95);
                if (this.type == Type.SLIME) this.vy = -260.0f;
                else if (this.type == Type.BED) this.vy = -155.0f;
                else if (this.type == Type.WIND) this.vy = -290.0f;
                else if (this.type == Type.COBWEB || this.type == Type.VINE || this.type == Type.HONEY || this.type == Type.TWISTING) this.vy = 28.0f;
                else this.vy = 0.0f;
            }
        } else if (this.state == PLACE) {
            if (this.type == Type.PEARL) {
                this.projX += this.projVx * dt; this.projY += this.projVy * dt; this.projVy += 340.0f * dt;
                if (this.stateTime > 0.42f) {
                    burst(this.curX + w * 0.5f, this.curY + h * 0.5f, 0xFFA855F7, 16, 85);
                    this.curX = this.baseX; this.curY = this.baseY;
                    burst(this.curX + w * 0.5f, this.curY + h * 0.5f, 0xFFD8B4FE, 18, 95);
                    this.showProj = false; this.state = RETURN; this.stateTime = 0.0f;
                }
                return;
            }
            if (this.type == Type.WIND && this.showProj) {
                this.projY += this.projVy * dt;
                if (this.stateTime > 0.14f) { this.showProj = false; burst(this.curX + w * 0.5f, groundY + h - 12, 0xFFE0F2FE, 22, 130); }
            }
            if (this.type == Type.SLIME || this.type == Type.BED || this.type == Type.WIND) {
                this.vy += 580.0f * dt; this.curY += this.vy * dt;
                if (this.curY >= groundY && this.vy > 0) { this.curY = groundY; this.vy = 0; }
            } else {
                this.curY = Math.min(groundY, this.curY + this.vy * dt);
            }
            if (this.stateTime >= 0.78f) {
                this.curY = groundY;
                if (this.type == Type.WIND) { this.state = RETURN; this.stateTime = 0.0f; }
                else { this.state = BREAK; this.stateTime = 0.0f; this.showTool = true; }
            }
        } else if (this.state == BREAK) {
            if (this.stateTime >= 0.55f) {
                burst(this.placedX + 8, this.placedY + 8, this.type.color, 18, 105);
                if (this.showWall) burst(this.placedX + 20, this.placedY + 8, 0xFFC08457, 14, 95);
                this.showPlaced = false; this.showWall = false; this.showTool = false;
                this.state = RETURN; this.stateTime = 0.0f;
            }
        } else if (this.state == RETURN) {
            float k = Math.min(1.0f, dt * 7.0f);
            this.curX += (this.baseX - this.curX) * k;
            this.curY += (this.baseY - this.curY) * k;
            if (Math.hypot(this.baseX - this.curX, this.baseY - this.curY) < 1.2) {
                this.curX = this.baseX; this.curY = this.baseY; this.state = IDLE;
            }
        }
    }

    private void burst(float x, float y, int col, int n, float spd) {
        var r = ThreadLocalRandom.current();
        for (int i = 0; i < MAX_P && n > 0; i++) {
            if (this.pLife[i] > 0) continue;
            float ang = r.nextFloat() * 6.28318f, sp = (0.35f + r.nextFloat() * 0.85f) * spd;
            this.px[i] = x; this.py[i] = y;
            this.pvx[i] = (float) Math.cos(ang) * sp;
            this.pvy[i] = (float) Math.sin(ang) * sp - 45.0f;
            this.pMax[i] = 0.38f + r.nextFloat() * 0.36f;
            this.pLife[i] = this.pMax[i];
            this.pSize[i] = 2 + r.nextInt(3);
            this.pCol[i] = col;
            n--;
        }
    }

    private void updateParticles(float dt) {
        for (int i = 0; i < MAX_P; i++) {
            if (this.pLife[i] <= 0) continue;
            this.pLife[i] -= dt;
            this.pvy[i] += 220.0f * dt;
            this.px[i] += this.pvx[i] * dt;
            this.py[i] += this.pvy[i] * dt;
        }
    }

    public void renderOverlay(GuiGraphicsExtractor g, Font font, int skinW, int skinH) {
        ensureItems();
        if (this.showWall) g.item(iPlank, (int) this.placedX + 12, (int) this.placedY - 2);
        if (this.showPlaced) {
            ItemStack st = switch (this.type) {
                case WATER -> iWater; case COBWEB -> iWeb; case BED -> iBed; case HAY -> iHay;
                case VINE -> iVine; case LADDER -> iLadder; case SLIME -> iSlime; case BOAT -> iBoat;
                case POWDER_SNOW -> iSnow; case SCAFFOLD -> iScaff; case HONEY -> iHoney;
                case TWISTING -> iTwist; default -> iWater;
            };
            g.item(st, (int) this.placedX, (int) this.placedY - 2);
        }
        if (this.showProj) {
            g.item(this.type == Type.PEARL ? iPearl : iWind, (int) this.projX - 8, (int) this.projY - 8);
        }
        if (this.showTool) {
            ItemStack tool = switch (this.type.toolKind) {
                case 0 -> iBucket; case 1 -> iSword; case 2 -> iPick; case 3 -> iHoe; case 4 -> iAxe; default -> null;
            };
            if (tool != null) {
                int swing = (int) (Math.sin(this.stateTime * 22.0f) * 6.0f);
                g.item(tool, (int) this.curX + skinW - 14 + swing / 2, (int) this.curY + skinH / 2 - 4 + swing);
            }
        }
        for (int i = 0; i < MAX_P; i++) {
            if (this.pLife[i] <= 0) continue;
            int a = Math.max(0, Math.min(255, Math.round((this.pLife[i] / this.pMax[i]) * 255.0f)));
            int sz = (int) this.pSize[i];
            g.fill((int) this.px[i], (int) this.py[i], (int) this.px[i] + sz, (int) this.py[i] + sz, PolyUI.withAlpha(this.pCol[i], a));
        }
        if (this.state == DRAG) {
            int cx = (int) (this.curX + skinW * 0.5f), pw = font.width("Drop to Clutch!") + 12;
            PolyUI.drawPill(g, font, cx - pw / 2, (int) Math.max(4, this.curY - 18), 15, "Drop to Clutch!", PolyUI.ACCENT_HOVER, PolyUI.withAlpha(PolyUI.BG_BASE, 0xD8), PolyUI.ACCENT);
        } else if (this.badgeTimer > 0) {
            int a = Math.max(20, Math.min(245, Math.round(Math.min(1.0f, this.badgeTimer / 0.45f) * 240.0f)));
            int cx = (int) (this.curX + skinW * 0.5f), pw = font.width(this.type.label) + 14;
            PolyUI.drawPill(g, font, cx - pw / 2, (int) Math.max(4, this.curY - 20), 16, this.type.label, PolyUI.withAlpha(this.type.color, a), PolyUI.withAlpha(PolyUI.BG_BASE, a), PolyUI.withAlpha(this.type.color, a));
        }
    }
}
