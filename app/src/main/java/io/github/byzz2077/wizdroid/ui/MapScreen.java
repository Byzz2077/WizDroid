package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.Growth;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;

/** The map with its title, the bar with what uses the space, and the choice of colours. */
final class MapScreen extends LinearLayout implements TreemapView.Listener {
    private static final int[] MODES = {R.string.file_type, R.string.age, R.string.growth};
    private static final int[] MODE_IDS = {R.id.mode_type, R.id.mode_age, R.id.mode_growth};

    private final MainActivity host;
    private final TitleBar bar;
    private final SplitBar usage;
    private final TextView[] modes = new TextView[MODES.length];
    private final LinearLayout legend;
    private final TextView legendFrom;
    private final TextView legendTo;
    private final View legendColors;
    private final FrameLayout frame;
    private final TextView tip;
    final TreemapView map;
    private Node folder;
    private MapColors.Mode mode = MapColors.Mode.TYPE;

    MapScreen(MainActivity host) {
        super(host);
        this.host = host;
        setOrientation(VERTICAL);
        bar = new TitleBar(host)
                .button(R.id.find, R.drawable.ic_search, R.string.search, host::startSearch)
                .button(R.id.menu, R.drawable.ic_more, R.string.menu, host::showMenu);
        addView(bar, Ui.wide());

        usage = new SplitBar(host);
        LayoutParams usageParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(10));
        usageParams.setMargins(dp(24), 0, dp(24), dp(13));
        addView(usage, usageParams);

        LinearLayout pills = Ui.row(host);
        pills.setPadding(dp(16), 0, dp(8), 0);
        for (int i = 0; i < MODES.length; i++) {
            MapColors.Mode choice = MapColors.Mode.values()[i];
            modes[i] = Ui.pill(host, host.getString(MODES[i]), () -> setMode(choice));
            modes[i].setId(MODE_IDS[i]);
            LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            params.rightMargin = dp(8);
            pills.addView(modes[i], params);
        }
        HorizontalScrollView scroll = new HorizontalScrollView(host);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(pills);
        LayoutParams pillParams = Ui.wide();
        pillParams.bottomMargin = dp(11);
        addView(scroll, pillParams);

        legend = Ui.row(host);
        legendFrom = Ui.text(host, 13, Ui.DIM, Ui.REGULAR);
        legendColors = new View(host);
        legendTo = Ui.text(host, 13, Ui.DIM, Ui.REGULAR);
        legend.addView(legendFrom);
        LayoutParams colorParams = new LayoutParams(0, dp(7), 1);
        colorParams.setMargins(dp(10), 0, dp(10), 0);
        legend.addView(legendColors, colorParams);
        legend.addView(legendTo);
        LayoutParams legendParams = Ui.wide();
        legendParams.setMargins(dp(24), 0, dp(24), dp(10));
        addView(legend, legendParams);

        frame = new FrameLayout(host);
        frame.setBackground(Ui.round(0xFF111114, dp(26)));
        frame.setClipToOutline(true);
        map = new TreemapView(host);
        map.setId(R.id.map);
        map.setContentDescription(host.getString(R.string.map_description));
        map.setListener(this);
        frame.addView(map);
        tip = Ui.text(host, 13, Ui.INK, Ui.REGULAR);
        tip.setText(R.string.tip);
        tip.setPadding(dp(16), dp(9), dp(16), dp(9));
        tip.setBackground(Ui.round(0xE0141418, dp(20)));
        FrameLayout.LayoutParams tipParams = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tipParams.bottomMargin = dp(14);
        frame.addView(tip, tipParams);
        Ui.show(tip, host.needsTip());
        LayoutParams mapParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        mapParams.setMargins(dp(8), 0, dp(8), dp(96));
        addView(frame, mapParams);
        showMode();
    }

    private int dp(float value) {
        return Ui.dp(getContext(), value);
    }

    Node folder() {
        return folder;
    }

    /** Goes to a folder. */
    void open(Node target, boolean animate) {
        folder = target;
        map.select(null);
        map.show(target, animate);
        showTitle();
    }

    /** The tree has changed. The folder shown must still be part of it. */
    void refresh() {
        applyColors();
        map.show(folder, true);
        showTitle();
        long[] sizes = {host.sizeOfGroup(R.string.apps), host.tree().files.size,
            host.sizeOfGroup(R.string.system_apps), host.sizeOfGroup(R.string.system),
            host.tree().hidden.size, host.tree().free.size};
        usage.set(new int[] {0xFF5B86D6, 0xFFE2666A, 0xFF4FB0AA, 0xFF7D8393, 0xFF94688D, Ui.LINE}, sizes);
    }

    private void showTitle() {
        boolean top = folder.parent == null;
        String detail = top
                ? host.getString(R.string.free_of, Sizes.format(host.tree().free.size),
                        Sizes.format(host.tree().capacity.device))
                : host.getString(R.string.two_facts, Sizes.format(folder.size),
                        Text.shareAndCount(host, folder, host.tree().capacity.device));
        bar.set(folder.name, detail, top ? null : () -> open(folder.parent, true));
        host.positionChanged();
    }

    // Colours

    void setMode(MapColors.Mode next) {
        if (next == MapColors.Mode.GROWTH && host.growth() == null) {
            host.say(R.string.growth_needs_history);
            return;
        }
        mode = next;
        showMode();
        applyColors();
    }

    private void applyColors() {
        Growth growth = mode == MapColors.Mode.GROWTH ? host.growth() : null;
        if (mode == MapColors.Mode.GROWTH && growth == null) {
            mode = MapColors.Mode.TYPE;
            showMode();
        }
        map.setColors(new MapColors(mode, growth));
    }

    private void showMode() {
        for (int i = 0; i < modes.length; i++) Ui.choose(modes[i], i == mode.ordinal(), Ui.RAISED);
        Ui.show(legend, mode != MapColors.Mode.TYPE);
        if (mode == MapColors.Mode.TYPE) return;
        boolean age = mode == MapColors.Mode.AGE;
        legendFrom.setText(age ? R.string.age_new : R.string.growth_shrank);
        legendTo.setText(age ? R.string.age_old : R.string.growth_grew);
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, age
                ? new int[] {MapColors.NEW, MapColors.MIDDLE, MapColors.OLD}
                : new int[] {MapColors.SHRANK, MapColors.NOTHING, MapColors.GREW});
        gradient.setCornerRadius(dp(4));
        legendColors.setBackground(gradient);
    }

    // Touch

    @Override
    public void onTouched(Node node) {
        hideTip();
        if (!host.isSelecting()) map.select(outlined(node));
    }

    @Override
    public void onSelect(Node node) {
        if (host.isSelecting()) host.togglePicked(node); else showDetails(node);
    }

    /** The details of a part are those of its app, so the outline goes around the app as well. */
    private Node outlined(Node node) {
        Node app = node.kind == Node.Kind.APP_PART ? node.parent : null;
        return app == null || app == folder ? node : app;
    }

    /** Opens the details of a node and keeps it visible above them. */
    void showDetails(Node node) {
        host.showDetails(node, false, () -> map.select(null));
        // After the sheet, because replacing one clears the selection that belonged to it.
        map.select(outlined(node));
        host.sheet().whenLaidOut(() -> {
            int[] place = new int[2];
            frame.getLocationInWindow(place);
            float top = place[1] - frame.getTranslationY();
            host.sheet().getLocationInWindow(place);
            float limit = place[1] + host.sheet().getHeight() - host.sheet().coveredHeight() - dp(12);
            float bottom = top + map.bottomOf(outlined(node));
            lift(Math.min(0, limit - bottom));
        });
    }

    void lift(float offset) {
        frame.animate().translationY(offset).setDuration(340)
                .setInterpolator(new PathInterpolator(0.22f, 1, 0.36f, 1));
    }

    @Override
    public void onOpen(Node node) {
        hideTip();
        host.sheet().close();
        open(node, true);
    }

    @Override
    public void onHold(Node node) {
        hideTip();
        host.togglePicked(node);
    }

    @Override
    public void onMoved() {
        hideTip();
    }

    private void hideTip() {
        if (tip.getVisibility() != VISIBLE || tip.getAlpha() < 1) return;
        host.tipSeen();
        tip.animate().alpha(0).setStartDelay(1200).setDuration(400).withEndAction(() -> Ui.show(tip, false));
    }
}
