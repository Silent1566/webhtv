package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.widget.LinearLayoutCompat;

public final class VodActionRow extends LinearLayoutCompat {
    public VodActionRow(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // 插件可能在加入底栏后才设置触摸焦点。Android 在抬手时若先取焦，就会跳过 onClick。
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child instanceof TextView text && text.getId() == View.NO_ID
                        && text.isClickable() && text.isFocusableInTouchMode() && !text.onCheckIsTextEditor()) {
                    text.setFocusableInTouchMode(false);
                }
            }
        }
        return super.dispatchTouchEvent(event);
    }
}
