package net.gta5phone;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

/**
 * Lightweight transparent overlay screen opened when the user enters the "Музыка" app
 * inside the phone. Unlocks the mouse cursor so the user can click Prev / Play-Pause / Next,
 * drag the volume slider, refresh the folder, and return without stopping playback.
 */
public class MusicPhoneScreen extends Screen {
    private boolean draggingVolume = false;

    // Cached hitboxes (exact same variables as rendering)
    private int backBtnX, backBtnY, backBtnW, backBtnH;
    private int refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH;
    private int prevBtnX, prevBtnY, prevBtnW, prevBtnH;
    private int playBtnX, playBtnY, playBtnW, playBtnH;
    private int nextBtnX, nextBtnY, nextBtnW, nextBtnH;
    private int volBarX, volBarY, volBarW, volBarH;
    private int folderBtnX, folderBtnY, folderBtnW, folderBtnH;

    public MusicPhoneScreen() {
        super(Text.literal("Музыка"));
    }

    @Override
    protected void init() {
        super.init();
        MusicPlayerManager.scanTracks();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Completely transparent — keep the game world crisp and visible
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MinecraftClient client = this.client != null ? this.client : MinecraftClient.getInstance();
        if (client == null || client.textRenderer == null) {
            return;
        }

        // Exact same phone position & size as PhoneRenderer
        int phoneH = PhoneRenderer.computePhoneHeight(this.height);
        int phoneW = PhoneRenderer.computePhoneWidth(phoneH);
        int marginX = 10;
        int marginY = 8;
        int px = this.width - phoneW - marginX;
        int py = this.height - phoneH - marginY;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // Phone drop shadow & titanium-gold frame
        PhoneRenderer.fillRounded(context, px + 3, py + 4, phoneW, phoneH, 10, 0x55000000);
        PhoneRenderer.fillRounded(context, px, py, phoneW, phoneH, 9, PhoneRenderer.FRAME_GOLD);
        PhoneRenderer.fillRounded(context, px + 1, py + 1, phoneW - 2, phoneH - 2, 8, 0xFF0C0F14);

        // Speaker & camera
        int speakerW = Math.max(16, phoneW / 4);
        int speakerX = px + (phoneW - speakerW) / 2;
        context.fill(speakerX, py + 4, speakerX + speakerW, py + 6, 0xFF2A313D);
        context.fill(speakerX + speakerW + 5, py + 4, speakerX + speakerW + 7, py + 6, PhoneRenderer.ACCENT);

        int sx = px + 4;
        int sy = py + 10;
        int sw = phoneW - 8;
        int sh = phoneH - 18;

        context.enableScissor(sx, sy, sx + sw, sy + sh);
        context.fillGradient(sx, sy, sx + sw, sy + sh, 0xFF1D202E, 0xFF1E1F30);
        context.fillGradient(sx, sy + sh / 2, sx + sw, sy + sh, 0x001E3A5F, 0x22FFBB53);

        // Header bar
        int headerH = 16;
        context.fill(sx, sy, sx + sw, sy + headerH, PhoneRenderer.BG_HEADER);
        context.fill(sx, sy + headerH - 1, sx + sw, sy + headerH, PhoneRenderer.ACCENT);

        backBtnX = sx + 3;
        backBtnY = sy + 3;
        backBtnW = (sw < 100) ? 24 : 30;
        backBtnH = 10;
        boolean hovBack = isInside(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);
        PhoneRenderer.fillRounded(context, backBtnX, backBtnY, backBtnW, backBtnH, 2, hovBack ? 0x66FFBB53 : 0x33FFBB53);
        String backTxt = (sw < 100) ? "‹ Наз" : "‹ Назад";
        PhoneRenderer.drawFittedCenteredText(context, this.textRenderer, backTxt,
                backBtnX + backBtnW / 2.0f, backBtnY + 2.5f, backBtnW - 3, 0.50f, PhoneRenderer.ACCENT_BRIGHT, false);

        refreshBtnW = 12;
        refreshBtnH = 10;
        refreshBtnX = sx + sw - refreshBtnW - 3;
        refreshBtnY = sy + 3;
        boolean hovRef = isInside(mouseX, mouseY, refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH);
        PhoneRenderer.fillRounded(context, refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH, 2, hovRef ? PhoneRenderer.ACCENT : 0x33FFFFFF);
        PhoneRenderer.drawCenteredScaledText(context, this.textRenderer, "↻",
                refreshBtnX + refreshBtnW / 2.0f, refreshBtnY + 1.5f, 0.62f, hovRef ? 0xFF1A140A : 0xFFFFFFFF, false);

        int iconSize = 10;
        int iconX = backBtnX + backBtnW + 3;
        int iconY = sy + 3;
        context.drawTexture(PhoneApp.MUSIC.getIcon(), iconX, iconY, iconSize, iconSize, 0.0f, 0.0f, 256, 256, 256, 256);

        int titleHeaderX = iconX + iconSize + 3;
        int maxHeaderTitleW = Math.max(10, refreshBtnX - titleHeaderX - 2);
        PhoneRenderer.drawFittedLeftText(context, this.textRenderer, "Музыка",
                titleHeaderX, sy + 5.0f, maxHeaderTitleW, 0.64f, 0xFFFFFFFF, true);

        // Anchor bottom-up so NOTHING ever overlaps the home indicator pill
        int homeBarReserve = 6;
        folderBtnW = sw - 12;
        folderBtnH = 12;
        folderBtnX = sx + 6;
        folderBtnY = sy + sh - homeBarReserve - folderBtnH - 2;

        volBarW = sw - 12;
        volBarH = 4;
        volBarX = sx + 6;
        volBarY = folderBtnY - volBarH - 4;
        int volLabelY = volBarY - 8;

        playBtnW = Math.min(26, Math.max(20, sw / 4));
        playBtnH = 18;
        int sideW = Math.min(20, Math.max(16, (sw - playBtnW - 22) / 2));
        int sideH = 16;
        int ctrlY = volLabelY - playBtnH - 4;

        int subY = ctrlY - 8;
        int titleY = subY - 9;

        // Album cover fills remaining top space cleanly with aspect 1:1
        int coverTop = sy + headerH + 4;
        int coverAvailH = Math.max(28, titleY - coverTop - 4);
        int coverSize = Math.min(sw - 18, coverAvailH);
        int coverX = sx + (sw - coverSize) / 2;
        int coverY = coverTop + (coverAvailH - coverSize) / 2;

        context.fill(coverX - 1, coverY - 1, coverX + coverSize + 1, coverY + coverSize + 1, 0x66FFBB53);
        Identifier coverId = MusicPlayerManager.getCurrentCoverId();
        if (coverId != null) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            context.drawTexture(coverId, coverX, coverY, coverSize, coverSize, 0.0f, 0.0f, 1, 1, 1, 1);
        } else {
            context.fillGradient(coverX, coverY, coverX + coverSize, coverY + coverSize, 0xFF282C3E, 0xFF5A3B12);
            float noteScale = Math.max(1.4f, coverSize / 26.0f);
            PhoneRenderer.drawCenteredScaledText(context, this.textRenderer, "♪",
                    coverX + coverSize / 2.0f, coverY + (coverSize - 8.0f * noteScale) / 2.0f,
                    noteScale, PhoneRenderer.ACCENT_BRIGHT, true);
        }

        // Track title (auto-fitted & trimmed to exact pixel width)
        MusicPlayerManager.Track track = MusicPlayerManager.getCurrentTrack();
        String title = (track != null) ? track.displayName() : "Нет треков";
        PhoneRenderer.drawFittedCenteredText(context, this.textRenderer, title,
                sx + sw / 2.0f, titleY, sw - 8, 0.62f, 0xFFFFFFFF, true);

        String sub = (MusicPlayerManager.getStatusText() != null)
                ? MusicPlayerManager.getStatusText()
                : (track != null
                    ? (MusicPlayerManager.getCurrentIndex() + 1) + " / " + MusicPlayerManager.getTrackCount()
                    : "M — папка");
        PhoneRenderer.drawFittedCenteredText(context, this.textRenderer, sub,
                sx + sw / 2.0f, subY, sw - 8, 0.50f, PhoneRenderer.ACCENT_BRIGHT, false);

        // Transport controls (Prev / Play-Pause / Next)
        playBtnX = sx + (sw - playBtnW) / 2;
        playBtnY = ctrlY;

        prevBtnX = playBtnX - sideW - 5;
        prevBtnY = ctrlY + 1;
        prevBtnW = sideW;
        prevBtnH = sideH;

        nextBtnX = playBtnX + playBtnW + 5;
        nextBtnY = ctrlY + 1;
        nextBtnW = sideW;
        nextBtnH = sideH;

        boolean hovPrev = isInside(mouseX, mouseY, prevBtnX, prevBtnY, prevBtnW, prevBtnH);
        boolean hovPlay = isInside(mouseX, mouseY, playBtnX, playBtnY, playBtnW, playBtnH);
        boolean hovNext = isInside(mouseX, mouseY, nextBtnX, nextBtnY, nextBtnW, nextBtnH);

        PhoneRenderer.fillRounded(context, prevBtnX, prevBtnY, prevBtnW, prevBtnH, 3, hovPrev ? 0xFF3E3524 : 0xCC222638);
        PhoneRenderer.fillRounded(context, playBtnX, playBtnY, playBtnW, playBtnH, 4, hovPlay ? PhoneRenderer.ACCENT_BRIGHT : PhoneRenderer.ACCENT);
        PhoneRenderer.fillRounded(context, nextBtnX, nextBtnY, nextBtnW, nextBtnH, 3, hovNext ? 0xFF3E3524 : 0xCC222638);

        PhoneRenderer.drawCenteredScaledText(context, this.textRenderer, "|◄",
                prevBtnX + prevBtnW / 2.0f, prevBtnY + (prevBtnH - 5.5f) / 2.0f, 0.62f, 0xFFFFFFFF, true);
        String playGlyph = MusicPlayerManager.isActivelyPlaying() ? "||" : "▶";
        PhoneRenderer.drawCenteredScaledText(context, this.textRenderer, playGlyph,
                playBtnX + playBtnW / 2.0f, playBtnY + (playBtnH - 6.0f) / 2.0f, 0.72f, 0xFF1A140A, false);
        PhoneRenderer.drawCenteredScaledText(context, this.textRenderer, "►|",
                nextBtnX + nextBtnW / 2.0f, nextBtnY + (nextBtnH - 5.5f) / 2.0f, 0.62f, 0xFFFFFFFF, true);

        // Volume label + slider
        int volPct = Math.round(MusicPlayerManager.getVolume() * 100.0f);
        PhoneRenderer.drawFittedLeftText(context, this.textRenderer, "Громк.",
                volBarX, volLabelY, volBarW / 2, 0.50f, 0xFFCBD5E1, false);
        String pctStr = volPct + "%";
        float pctScale = 0.50f;
        int pw = Math.round(this.textRenderer.getWidth(pctStr) * pctScale);
        PhoneRenderer.drawScaledText(context, this.textRenderer, pctStr,
                volBarX + volBarW - pw, volLabelY, pctScale, PhoneRenderer.ACCENT_BRIGHT, false);

        context.fill(volBarX, volBarY, volBarX + volBarW, volBarY + volBarH, 0xFF1F2433);
        int fillW = Math.round(volBarW * MusicPlayerManager.getVolume());
        context.fill(volBarX, volBarY, volBarX + fillW, volBarY + volBarH, PhoneRenderer.ACCENT);
        int knobX = MathHelper.clamp(volBarX + fillW, volBarX + 2, volBarX + volBarW - 2);
        context.fill(knobX - 2, volBarY - 1, knobX + 2, volBarY + volBarH + 1, 0xFFFFFFFF);

        // Folder button (M)
        boolean hovFolder = isInside(mouseX, mouseY, folderBtnX, folderBtnY, folderBtnW, folderBtnH);
        PhoneRenderer.fillRounded(context, folderBtnX, folderBtnY, folderBtnW, folderBtnH, 2, hovFolder ? 0xFF3E3524 : 0xCC222638);
        PhoneRenderer.drawFittedCenteredText(context, this.textRenderer, "Папка (M)",
                folderBtnX + folderBtnW / 2.0f, folderBtnY + 3.5f, folderBtnW - 6, 0.52f, 0xFFE2E8F0, false);

        // Bottom gesture pill
        int barW = Math.max(24, sw / 3);
        context.fill(sx + (sw - barW) / 2, sy + sh - 4, sx + (sw + barW) / 2, sy + sh - 2, 0xCCFFFFFF);

        context.disableScissor();
        RenderSystem.disableBlend();
    }

    private void updateVolumeFromMouse(double mouseX) {
        if (volBarW <= 0) return;
        float t = (float) ((mouseX - volBarX) / (double) volBarW);
        MusicPlayerManager.setVolume(MathHelper.clamp(t, 0.0f, 1.0f));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (isInside(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH)) {
            this.close();
            return true;
        }
        if (isInside(mouseX, mouseY, refreshBtnX, refreshBtnY, refreshBtnW, refreshBtnH)) {
            MusicPlayerManager.scanTracks();
            PhoneSounds.play(PhoneSounds.PHONE_NAV, 1.1f, 0.6f);
            return true;
        }
        if (isInside(mouseX, mouseY, prevBtnX, prevBtnY, prevBtnW, prevBtnH)) {
            MusicPlayerManager.prevTrack();
            PhoneSounds.play(PhoneSounds.PHONE_NAV, 0.9f, 0.55f);
            return true;
        }
        if (isInside(mouseX, mouseY, playBtnX, playBtnY, playBtnW, playBtnH)) {
            MusicPlayerManager.togglePlayPause();
            PhoneSounds.play(PhoneSounds.PHONE_SELECT, 1.0f, 0.6f);
            return true;
        }
        if (isInside(mouseX, mouseY, nextBtnX, nextBtnY, nextBtnW, nextBtnH)) {
            MusicPlayerManager.nextTrack();
            PhoneSounds.play(PhoneSounds.PHONE_NAV, 1.1f, 0.55f);
            return true;
        }
        if (isInside(mouseX, mouseY, volBarX - 4, volBarY - 5, volBarW + 8, volBarH + 10)) {
            draggingVolume = true;
            updateVolumeFromMouse(mouseX);
            return true;
        }
        if (isInside(mouseX, mouseY, folderBtnX, folderBtnY, folderBtnW, folderBtnH)) {
            MusicPlayerManager.openMusicFolder();
            PhoneSounds.play(PhoneSounds.PHONE_SELECT, 1.0f, 0.6f);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingVolume && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateVolumeFromMouse(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggingVolume = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            this.close();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_M) {
            MusicPlayerManager.openMusicFolder();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            MusicPlayerManager.togglePlayPause();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT) {
            MusicPlayerManager.prevTrack();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            MusicPlayerManager.nextTrack();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        PhoneSounds.play(PhoneSounds.PHONE_BACK, 1.0f, 0.65f);
        // Music keeps playing in the background!
        PhoneState.returnHomeFromMusic();
        super.close();
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
