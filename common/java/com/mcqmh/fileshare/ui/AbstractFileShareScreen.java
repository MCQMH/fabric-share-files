package com.mcqmh.fileshare.ui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import com.mcqmh.fileshare.Approval;
import com.mcqmh.fileshare.Config;
import com.mcqmh.fileshare.FileShareMod;
import com.mcqmh.fileshare.HttpFileServer;
import com.mcqmh.fileshare.Msg;
import com.mcqmh.fileshare.Net;
import com.mcqmh.fileshare.Pending;
import com.mcqmh.fileshare.Queue;
import com.mcqmh.fileshare.ShareCode;
import com.mcqmh.fileshare.ShareRegistry;
import com.mcqmh.fileshare.TransferClient;

public abstract class AbstractFileShareScreen extends Screen {
    private static final int MARGIN = 40;
    private static final int ROW_H = 32;
    private static final int ROW_PITCH = 36;
    private static final int BROWSER_ROW_H = 24;
    private static final int BROWSER_PITCH = 28;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;

    protected final List<ShareRegistry.Entry> entries = new ArrayList<>();
    protected final List<Queue.Item> queue = new ArrayList<>();
    protected final List<Pending.Item> requests = new ArrayList<>();
    private final List<TransferClient.Snapshot> snapshots = new ArrayList<>();
    private final List<Path> browserDirs = new ArrayList<>();
    private final List<Path> browserFiles = new ArrayList<>();
    private int scroll = 0;
    private int browserScroll = 0;
    private EditBox codeField;

    protected AbstractFileShareScreen(Component title) {
        super(title);
    }

    private int bandTop() {
        return this.height - MARGIN - 20;
    }

    private int listBottom() {
        return bandTop() - 12;
    }

    @Override
    protected void init() {
        reloadData();
        scroll = Math.max(0, Math.min(scroll, mainMaxScroll()));
        browserScroll = Math.max(0, Math.min(browserScroll, browserMaxScroll()));

        int tabW = 120;
        int gap = 8;
        int startX = (this.width - (tabW * 3 + gap * 2)) / 2;
        for (int i = 0; i < FileShareUi.TABS.length; i++) {
            final int index = i;
            addWidget(button(Component.literal(FileShareUi.TABS[i]), b -> {
                FileShareUi.tab = index;
                FileShareUi.form = false;
                FileShareUi.browser = false;
                scroll = 0;
                browserScroll = 0;
                rebuildWidgets();
            }, startX + i * (tabW + gap), 40, tabW, 20, null));
        }
        if (FileShareUi.browser) {
            buildBrowser();
            return;
        }
        if (FileShareUi.tab == 0) {
            buildShareRows();
            addFab(b -> openBrowser(homeDir(), false), "Pick a file to share");
        } else if (FileShareUi.tab == 1) {
            if (FileShareUi.form) {
                buildGetForm();
            } else {
                buildQueueRows();
                addFab(b -> {
                    FileShareUi.form = true;
                    rebuildWidgets();
                }, "Get by share code");
            }
        } else if (FileShareUi.tab == 2) {
            buildRequestRows();
        }
    }

    private void reloadData() {
        entries.clear();
        entries.addAll(ShareRegistry.all());
        queue.clear();
        queue.addAll(Queue.all());
        requests.clear();
        requests.addAll(Pending.list());
        snapshots.clear();
        snapshots.addAll(TransferClient.snapshots());
    }

    private void buildShareRows() {
        int x = MARGIN;
        int w = this.width - MARGIN * 2;
        int i = 0;
        for (ShareRegistry.Entry entry : entries) {
            int rowY = rowTop(i);
            if (visible(rowY)) {
                final ShareRegistry.Entry e = entry;
                addWidget(button(Component.literal("Code"), b -> copy(e), x + w - 136, rowY, 64, 20, "Copy share code"));
                addWidget(button(Component.literal("Stop"), b -> stop(e), x + w - 68, rowY, 64, 20, "Stop sharing"));
            }
            i++;
        }
    }

    private void buildQueueRows() {
        int x = MARGIN;
        int w = this.width - MARGIN * 2;
        int i = 0;
        for (Queue.Item item : queue) {
            int rowY = rowTop(i);
            if (visible(rowY)) {
                final Queue.Item fi = item;
                TransferClient.Snapshot snapshot = snapshot(fi.name);
                boolean held = snapshot != null && snapshot.held;
                addWidget(button(Component.literal(held ? "Resume" : "Pause"), b -> pauseResume(fi),
                        x + w - 136, rowY, 64, 20, held ? "Resume download" : "Pause download"));
                addWidget(button(Component.literal("Cancel"), b -> cancel(fi),
                        x + w - 68, rowY, 64, 20, "Cancel and delete part file"));
            }
            i++;
        }
    }

    private void buildRequestRows() {
        int x = MARGIN;
        int w = this.width - MARGIN * 2;
        int i = 0;
        for (Pending.Item item : requests) {
            int rowY = rowTop(i);
            if (visible(rowY)) {
                final Pending.Item fi = item;
                addWidget(button(Component.literal("Agree"), b -> agree(fi),
                        x + w - 136, rowY, 64, 20, "Allow this download"));
                addWidget(button(Component.literal("Deny"), b -> deny(fi),
                        x + w - 68, rowY, 64, 20, "Block and abort transfer"));
            }
            i++;
        }
    }

    private void addFab(Button.OnPress onPress, String tip) {
        addWidget(button(Component.literal("+"), onPress,
                this.width - MARGIN - 56, bandTop(), 56, 20, tip));
    }

    private void buildBrowser() {
        Path current = browserDir();
        browserDirs.clear();
        browserFiles.clear();
        if (current == null) {
            for (File root : File.listRoots()) {
                browserDirs.add(root.toPath());
            }
            if (!isWindows()) {
                browserDirs.add(homeDir());
            }
        } else {
            try (var children = Files.list(current)) {
                children.forEach(child -> {
                    if (Files.isDirectory(child)) {
                        browserDirs.add(child);
                    } else {
                        browserFiles.add(child);
                    }
                });
            } catch (IOException ignored) {
            }
        }
        browserDirs.sort((a, b) -> rootLabel(a).compareToIgnoreCase(rootLabel(b)));
        browserFiles.sort((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()));

        int x = MARGIN;
        int w = this.width - MARGIN * 2;
        if (current != null) {
            boolean atRoot = current.getParent() == null;
            addWidget(button(Component.literal("Up"), b -> {
                if (atRoot) {
                    goRoots();
                } else {
                    navigate(current.getParent());
                }
            }, x, 64, 80, 20, atRoot ? "All drives" : "Parent folder"));
        }
        int i = 0;
        for (Path dir : browserDirs) {
            final Path child = dir;
            int rowY = browserRowTop(i);
            if (browserVisible(rowY)) {
                addWidget(button(Component.literal(clip(rootLabel(child), w - 16)), b -> navigate(child),
                        x, rowY, w, BROWSER_ROW_H, null));
            }
            i++;
        }
        if (current != null && !FileShareUi.browserPickFolder) {
            for (Path file : browserFiles) {
                final Path child = file;
                int rowY = browserRowTop(i);
                if (browserVisible(rowY)) {
                    addWidget(button(Component.literal(clip(file.getFileName().toString(), w - 16)), b -> {
                        FileShareUi.browserSelected = child.toString();
                        rebuildWidgets();
                    }, x, rowY, w, BROWSER_ROW_H, null));
                }
                i++;
            }
        }
        addWidget(button(Component.literal("Cancel"), b -> cancelBrowser(),
                x, bandTop(), 120, 20, "Discard changes"));
        addWidget(button(Component.literal("OK"), b -> confirmBrowser(),
                x + w - 120, bandTop(), 120, 20, "Confirm"));
    }

    private void buildGetForm() {
        int px = MARGIN;
        int w = this.width - MARGIN * 2;
        codeField = new EditBox(this.font, px, 110, w, 20, Component.literal("Share code"));
        codeField.setMaxLength(24);
        codeField.setHint(Component.literal("Enter share code"));
        codeField.setTextColor(WHITE);
        addField(codeField);
        addWidget(button(Component.literal("Cancel"), b -> cancelForm(),
                px, bandTop(), 120, 20, "Back to downloads"));
        addWidget(button(Component.literal("Folder"), b -> openBrowser(FileShareMod.defaultDownloadDir(), true),
                px + w / 2 - 60, bandTop(), 120, 20, "Pick download folder"));
        addWidget(button(Component.literal("OK"), b -> submitCode(),
                px + w - 120, bandTop(), 120, 20, "Start download"));
        setInitialFocus(codeField);
    }

    private int rowTop(int i) {
        return 72 + i * ROW_PITCH - scroll;
    }

    private int browserRowTop(int i) {
        return 92 + i * BROWSER_PITCH - browserScroll;
    }

    private boolean visible(int rowY) {
        return rowY + ROW_H >= 72 && rowY <= listBottom();
    }

    private boolean browserVisible(int rowY) {
        return rowY + BROWSER_ROW_H >= 92 && rowY <= listBottom();
    }

    private int rowCount() {
        if (FileShareUi.browser) {
            return 0;
        }
        if (FileShareUi.tab == 1 && FileShareUi.form) {
            return 0;
        }
        return switch (FileShareUi.tab) {
            case 1 -> queue.size();
            case 2 -> requests.size();
            default -> entries.size();
        };
    }

    private int mainMaxScroll() {
        int visible = listBottom() - 72;
        return Math.max(0, rowCount() * ROW_PITCH - visible);
    }

    private int browserCount() {
        int n = browserDirs.size();
        if (!FileShareUi.browserPickFolder) {
            n += browserFiles.size();
        }
        return n;
    }

    private int browserMaxScroll() {
        int visible = listBottom() - 92;
        return Math.max(0, browserCount() * BROWSER_PITCH - visible);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (FileShareUi.browser) {
            browserScroll = Math.max(0, Math.min(browserScroll - (int) Math.round(scrollY * 24), browserMaxScroll()));
            rebuildWidgets();
            return true;
        }
        scroll = Math.max(0, Math.min(scroll - (int) Math.round(scrollY * 24), mainMaxScroll()));
        rebuildWidgets();
        return true;
    }

    @Override
    public void tick() {
        snapshots.clear();
        snapshots.addAll(TransferClient.snapshots());
        int before = entries.size() + queue.size() + requests.size();
        entries.clear();
        entries.addAll(ShareRegistry.all());
        queue.clear();
        queue.addAll(Queue.all());
        requests.clear();
        requests.addAll(Pending.list());
        int after = entries.size() + queue.size() + requests.size();
        if (after != before) {
            rebuildWidgets();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) {
            if (FileShareUi.browser) {
                cancelBrowser();
                return true;
            }
            if (FileShareUi.form) {
                cancelForm();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        if (FileShareUi.browser) {
            cancelBrowser();
            return;
        }
        if (FileShareUi.form) {
            cancelForm();
            return;
        }
        super.onClose();
    }

    protected void paint(GuiGraphicsExtractor g) {
        g.centeredText(this.font, Component.literal("Share Files"), this.width / 2, 18, WHITE);
        int px = MARGIN;
        if (FileShareUi.browser) {
            Path current = browserDir();
            if (current == null) {
                g.text(this.font, Component.literal("This PC"), px, 70, GRAY);
            } else {
                boolean atRoot = current.getParent() == null;
                int breadcrumbX = atRoot ? px + 96 : px;
                g.text(this.font, Component.literal(clip(current.toString(), this.width - 2 * MARGIN - 16)), breadcrumbX, 70, GRAY);
            }
            if (browserCount() == 0) {
                g.text(this.font, Component.literal("No files or folders."), px, 92, GRAY);
            }
            return;
        }
        if (FileShareUi.tab == 1 && FileShareUi.form) {
            g.text(this.font, Component.literal("Share code"), px, 92, GRAY);
            g.text(this.font, Component.literal("Enter the code you received from the sender."), px, 140, GRAY);
            String dir = Config.downloadDir == null || Config.downloadDir.isEmpty()
                    ? FileShareMod.defaultDownloadDir().toString() : Config.downloadDir;
            g.text(this.font, Component.literal(clip("Download folder: " + dir, this.width - 2 * MARGIN)), px, 166, GRAY);
            return;
        }
        if (FileShareUi.tab == 1) {
            paintQueue(g, px);
        } else if (FileShareUi.tab == 2) {
            paintRequests(g, px);
        } else {
            paintShare(g, px);
        }
    }

    protected void paintOverlay(GuiGraphicsExtractor g) {
        if (FileShareUi.browser) {
            drawScrollbar(g, browserCount(), 92, listBottom(), browserScroll, BROWSER_PITCH);
        } else if (!(FileShareUi.tab == 1 && FileShareUi.form)) {
            drawScrollbar(g, rowCount(), 72, listBottom(), scroll, ROW_PITCH);
        }
    }

    private void paintShare(GuiGraphicsExtractor g, int px) {
        if (entries.isEmpty()) {
            g.text(this.font, Component.literal("No shares yet."), px, 72, GRAY);
            return;
        }
        int textW = this.width - 2 * MARGIN - 150;
        int i = 0;
        for (ShareRegistry.Entry e : entries) {
            int rowY = rowTop(i);
            if (visible(rowY)) {
                g.text(this.font, Component.literal(clip(e.name(), textW)), px, rowY + 4, WHITE);
                g.text(this.font, Component.literal(clip(e.path, textW)), px, rowY + 16, GRAY);
            }
            i++;
        }
    }

    private void paintQueue(GuiGraphicsExtractor g, int px) {
        if (queue.isEmpty()) {
            g.text(this.font, Component.literal("No downloads yet."), px, 72, GRAY);
            return;
        }
        int textW = this.width - 2 * MARGIN - 150;
        int i = 0;
        for (Queue.Item item : queue) {
            int rowY = rowTop(i);
            if (visible(rowY)) {
                String owner = item.owner.isEmpty() ? "?" : item.owner;
                g.text(this.font, Component.literal(clip(item.name + " (" + owner + ")", textW)), px, rowY + 4, WHITE);
                TransferClient.Snapshot snapshot = snapshot(item.name);
                if (snapshot != null && snapshot.total > 0) {
                    long pct = Math.min(100L, snapshot.written * 100L / snapshot.total);
                    g.text(this.font, Component.literal(pct + "%"), px + 144, rowY + 16, GRAY);
                } else {
                    g.text(this.font, Component.literal("Waiting..."), px, rowY + 16, GRAY);
                }
            }
            i++;
        }
    }

    private void paintRequests(GuiGraphicsExtractor g, int px) {
        if (requests.isEmpty()) {
            g.text(this.font, Component.literal("No requests yet."), px, 72, GRAY);
            return;
        }
        int textW = this.width - 2 * MARGIN - 150;
        int i = 0;
        for (Pending.Item item : requests) {
            int rowY = rowTop(i);
            if (visible(rowY)) {
                g.text(this.font, Component.literal(clip(item.who, textW)), px, rowY + 4, WHITE);
                g.text(this.font, Component.literal(clip("wants to get your file (" + item.file + ")", textW)), px, rowY + 16, GRAY);
            }
            i++;
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor g, int count, int top, int bottom, int offset, int pitch) {
        int trackX = this.width - MARGIN - 5;
        int trackW = 5;
        int trackH = bottom - top;
        int capacity = Math.max(1, trackH / pitch);
        if (count <= capacity) {
            return;
        }
        g.fill(trackX, top, trackX + trackW, bottom, 0xFF808080);
        int thumbH = Math.max(16, trackH * capacity / count);
        int maxOffset = Math.max(1, count * pitch - capacity * pitch);
        int thumbY = top + (trackH - thumbH) * offset / maxOffset;
        g.fill(trackX, thumbY, trackX + trackW, thumbY + thumbH, 0xFF555555);
    }

    private String clip(String s, int maxW) {
        if (s == null) {
            return "";
        }
        if (this.font.width(s) <= maxW) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s);
        while (sb.length() > 0 && this.font.width(sb.toString() + "…") > maxW) {
            sb.deleteCharAt(sb.length() - 1);
        }
        return sb + "…";
    }

    private TransferClient.Snapshot snapshot(String name) {
        for (TransferClient.Snapshot snapshot : snapshots) {
            if (snapshot.name.equals(name)) {
                return snapshot;
            }
        }
        return null;
    }

    private void copy(ShareRegistry.Entry entry) {
        String code = ShareRegistry.codeOf(entry);
        Minecraft.getInstance().keyboardHandler.setClipboard(code);
        Msg.chat("Share code copied: " + code);
    }

    private void stop(ShareRegistry.Entry entry) {
        ShareRegistry.remove(entry);
        Msg.chat("Stopped sharing " + entry.name() + ".");
        rebuildWidgets();
    }

    private void pauseResume(Queue.Item item) {
        TransferClient.Snapshot snapshot = snapshot(item.name);
        if (snapshot != null && snapshot.held) {
            TransferClient.resumeIn(item.owner, item.name);
        } else {
            TransferClient.pauseIn(item.owner, item.name);
        }
        rebuildWidgets();
    }

    private void cancel(Queue.Item item) {
        item.cancelled = true;
        Queue.remove(item);
        TransferClient.stopIn(item.owner, item.name);
        rebuildWidgets();
    }

    private void agree(Pending.Item item) {
        Approval.allow(item.id, item.who);
        Msg.chat("Allowed " + item.who + " to get " + item.file + ".");
        rebuildWidgets();
    }

    private void deny(Pending.Item item) {
        Approval.deny(item.id, item.who);
        HttpFileServer.abort(item.id, item.who);
        Msg.chat("Denied " + item.who + " on " + item.file + ".");
        rebuildWidgets();
    }

    private void submitCode() {
        String code = codeField == null ? "" : codeField.getValue().trim();
        ShareCode.Info info = ShareCode.decode(code);
        if (info == null) {
            Msg.chat(Msg.BAD_CODE);
            return;
        }
        TransferClient.start(info, FileShareMod.defaultDownloadDir());
        FileShareUi.form = false;
        rebuildWidgets();
    }

    private void cancelForm() {
        FileShareUi.form = false;
        codeField = null;
        rebuildWidgets();
    }

    private static Path homeDir() {
        return Path.of(System.getProperty("user.home"));
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("windows");
    }

    private String rootLabel(Path p) {
        if (p.equals(homeDir())) {
            return "Home";
        }
        if (p.getParent() == null) {
            return p.toString();
        }
        Path name = p.getFileName();
        return name == null ? p.toString() : name.toString();
    }

    private Path browserDir() {
        if (FileShareUi.browserAtRoots) {
            return null;
        }
        Path fallback = homeDir();
        if (FileShareUi.browserPath.isEmpty()) {
            return fallback;
        }
        try {
            Path p = Path.of(FileShareUi.browserPath);
            return Files.isDirectory(p) ? p : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private void openBrowser(Path dir, boolean pickFolder) {
        FileShareUi.browser = true;
        FileShareUi.form = false;
        FileShareUi.browserPickFolder = pickFolder;
        FileShareUi.browserAtRoots = false;
        FileShareUi.browserPath = dir.toString();
        FileShareUi.browserSelected = "";
        codeField = null;
        rebuildWidgets();
    }

    private void navigate(Path dir) {
        FileShareUi.browserAtRoots = false;
        FileShareUi.browserPath = dir.toString();
        FileShareUi.browserSelected = "";
        rebuildWidgets();
    }

    private void goRoots() {
        FileShareUi.browserAtRoots = true;
        FileShareUi.browserPath = "";
        FileShareUi.browserSelected = "";
        rebuildWidgets();
    }

    private void cancelBrowser() {
        FileShareUi.browser = false;
        FileShareUi.browserAtRoots = false;
        FileShareUi.browserSelected = "";
        codeField = null;
        rebuildWidgets();
    }

    private void confirmBrowser() {
        if (FileShareUi.browserAtRoots) {
            return;
        }
        if (FileShareUi.browserPickFolder) {
            Path dir = FileShareUi.browserSelected.isEmpty() ? browserDir() : Path.of(FileShareUi.browserSelected);
            Config.downloadDir = dir.toString();
            Config.save();
            Msg.chat("Download folder: " + Config.downloadDir);
        } else if (!FileShareUi.browserSelected.isEmpty()) {
            String raw = FileShareUi.browserSelected;
            try {
                ShareRegistry.Entry entry = ShareRegistry.add(raw, "", HttpFileServer.port());
                if (entry == null) {
                    Msg.chat(Msg.FAIL);
                } else {
                    ShareRegistry.retarget(entry, Net.pick(), HttpFileServer.port());
                    Msg.chat(entry.name() + " is shared. Code: " + ShareRegistry.codeOf(entry));
                }
            } catch (ShareRegistry.TooBigException e) {
                Msg.chat(Msg.TOO_BIG);
            } catch (Exception e) {
                Msg.chat(Msg.FAIL);
            }
        }
        FileShareUi.browser = false;
        FileShareUi.browserSelected = "";
        codeField = null;
        rebuildWidgets();
    }

    private Button button(Component msg, Button.OnPress onPress, int x, int y, int w, int h, String tip) {
        Button b = Button.builder(msg, onPress).bounds(x, y, w, h).build();
        if (tip != null && !tip.isEmpty()) {
            b.setTooltip(Tooltip.create(Component.literal(tip)));
        }
        return b;
    }

    protected Button addWidget(Button widget) {
        return addRenderableWidget(widget);
    }

    protected void addField(EditBox field) {
        addRenderableWidget(field);
    }
}
