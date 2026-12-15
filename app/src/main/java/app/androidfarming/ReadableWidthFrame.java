package app.androidfarming;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Keeps a screen to a readable width. When the window is wider than maxPx the content is
 * centred in a column of maxPx; when it is narrower the content simply fills the window.
 */
final class ReadableWidthFrame extends FrameLayout {
    private final int maxPx;

    ReadableWidthFrame(Context context, int maxPx) {
        super(context);
        this.maxPx = maxPx;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec);
        int height = MeasureSpec.getSize(heightSpec);
        int width = Math.min(available, this.maxPx);
        int childWidthSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
        int childHeightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != View.GONE) {
                measureChild(child, childWidthSpec, childHeightSpec);
            }
        }
        setMeasuredDimension(available, height);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = Math.min(right - left, this.maxPx);
        int offset = ((right - left) - width) / 2;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == View.GONE) {
                continue;
            }
            child.layout(offset, 0, offset + width, bottom - top);
        }
    }
}
