package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import java.util.ArrayList;
import java.util.List;

/** A screen with a large title, some fixed controls, and a scrolling page of cards and rows. */
final class ListScreen extends LinearLayout {
    final TitleBar bar;
    /** Controls between the title and the list that do not scroll. */
    final LinearLayout controls;
    private final ListView list;
    private final Items items = new Items();

    ListScreen(Context context) {
        super(context);
        setOrientation(VERTICAL);
        bar = new TitleBar(context);
        addView(bar, Ui.wide());
        controls = Ui.column(context);
        addView(controls, Ui.wide());
        list = new ListView(context);
        list.setId(R.id.list);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setVerticalScrollBarEnabled(false);
        list.setClipToPadding(false);
        int side = Ui.dp(context, 10);
        list.setPadding(side, 0, side, Ui.dp(context, 118));
        list.setAdapter(items);
        list.setItemsCanFocus(true);
        FrameLayout frame = new FrameLayout(context);
        frame.addView(list);
        addView(frame, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
    }

    /** Shows {@link Row}s and {@link View}s from top to bottom. */
    void show(List<Object> contents, boolean keepPosition) {
        int first = list.getFirstVisiblePosition();
        View top = list.getChildAt(0);
        int offset = top == null ? 0 : top.getTop() - list.getPaddingTop();
        items.contents = contents;
        items.notifyDataSetChanged();
        if (keepPosition) {
            list.setSelectionFromTop(first, offset);
        } else {
            list.setSelection(0);
            list.setAlpha(0);
            list.setTranslationY(Ui.dp(getContext(), 12));
            list.animate().alpha(1).translationY(0).setDuration(220);
        }
    }

    /** Wraps a card so that there is space around it. */
    static View spaced(View card, int top, int bottom) {
        FrameLayout frame = new FrameLayout(card.getContext());
        frame.setPadding(0, Ui.dp(card.getContext(), top), 0, Ui.dp(card.getContext(), bottom));
        frame.addView(card);
        return frame;
    }

    static View gap(Context context, int height) {
        View gap = new View(context);
        gap.setLayoutParams(new AbsListView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, height)));
        return gap;
    }

    static View note(Context context, CharSequence text) {
        TextView note = Ui.paragraph(context, 0);
        note.setText(text);
        note.setTextColor(Ui.DIM);
        note.setPadding(Ui.dp(context, 14), 0, Ui.dp(context, 14), Ui.dp(context, 10));
        return note;
    }

    /** Fills an otherwise empty page. */
    static View empty(Context context, int text) {
        TextView view = Ui.paragraph(context, text);
        view.setTextColor(Ui.DIM);
        view.setTextSize(15);
        view.setGravity(android.view.Gravity.CENTER);
        int side = Ui.dp(context, 30);
        view.setPadding(side, Ui.dp(context, 56), side, side);
        return view;
    }

    private static final class Items extends BaseAdapter {
        List<Object> contents = new ArrayList<>();

        @Override
        public int getCount() {
            return contents.size();
        }

        @Override
        public Object getItem(int position) {
            return contents.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getItemViewType(int position) {
            return getItem(position) instanceof Row ? 0 : IGNORE_ITEM_VIEW_TYPE;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return false;
        }

        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            Object item = getItem(position);
            if (item instanceof View) return (View) item;
            RowView view = recycled instanceof RowView
                    ? (RowView) recycled : new RowView(parent.getContext(), Ui.CARD);
            view.bind((Row) item);
            return view;
        }
    }
}
