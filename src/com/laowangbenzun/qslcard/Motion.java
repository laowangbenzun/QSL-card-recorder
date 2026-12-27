package com.laowangbenzun.qslcard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.animation.TimeInterpolator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.AbsListView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * HyperOS 4 超流体动效引擎：
 * - 物理弹簧（回弹 1 -> 1.06 -> 0.985 -> 1.008 -> 1）与强调曲线
 * - 超流体胶囊：沿运动方向速度感拉伸 scaleX、反向微收 scaleY（体积守恒、0 起止值不瞬跳）
 * - 无闪空波前队列入场（alpha 从 0.28 柔和浮现，单时间轴精确驱动，取消同步落准终态）
 * - 无文字拉伸的一镜到底展开（等比缩放 + 圆角玻璃展开底板在底层延伸，文字绝不压扁拉长）
 * - 触点光效追踪、按压滑出/滑回恢复、多指手势防卡死
 */
public final class Motion {

    public static final TimeInterpolator EASE_OUT = new DecelerateInterpolator(1.8f);
    public static final TimeInterpolator EMPHASIZED = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
    public static final TimeInterpolator SPRING = new springCurve();
    /**
     * 超流体液态弹簧（阻尼比 ζ=0.72 的欠阻尼解析解）：起步零初速度柔接、中段一次约 3.8% 精致超调、尾段迅速收敛。
     * 比传统 Overshoot 插值器不生硬，比强弹 SPRING 更克制高级，适合弹窗弹出、按钮松手与滑块回弹。
     */
    public static final TimeInterpolator LIQUID_SPRING = new liquidSpringCurve();

    private static class liquidSpringCurve implements TimeInterpolator {
        @Override
        public float getInterpolation(float t) {
            if (t <= 0f) return 0f;
            if (t >= 1f) return 1f;
            float decay = (float) Math.exp(-7.82f * t);
            float osc = (float) Math.cos(8.43f * t) + 0.928f * (float) Math.sin(8.43f * t);
            return 1f - decay * osc;
        }
    }

    /** Robolectric 测试可通过此静态字段控制动画开关（默认 null 走系统缩放器）。 */
    static Float testAnimatorScale = null;

    private static Float cachedScale = null;
    private static long cachedAtMs = 0L;

    private Motion() {}

    private static class springCurve implements TimeInterpolator {
        @Override
        public float getInterpolation(float t) {
            if (t <= 0f) return 0f;
            if (t >= 1f) return 1f;
            // 欠阻尼弹簧解析近似：收敛于 1，在 t≈0.38 处超调到约 1.06
            float decay = (float) Math.exp(-5.2f * t);
            float osc = (float) Math.cos(2.6 * Math.PI * t - 0.3);
            float val = 1f - decay * (0.955f * osc + 0.295f * (float) Math.sin(2.6 * Math.PI * t));
            return val;
        }
    }

    public static int dp(Context ctx, float v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    public static boolean animationsEnabled(Context ctx) {
        if (testAnimatorScale != null) return testAnimatorScale > 0.001f;
        long now = System.currentTimeMillis();
        if (cachedScale == null || now - cachedAtMs > 400L) {
            float s = 1f;
            try {
                s = android.provider.Settings.Global.getFloat(ctx.getContentResolver(),
                        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            } catch (Throwable ignored) {
                try {
                    s = android.provider.Settings.System.getFloat(ctx.getContentResolver(),
                            "animator_duration_scale", 1f);
                } catch (Throwable ignored2) { }
            }
            cachedScale = s;
            cachedAtMs = now;
        }
        return cachedScale > 0.001f;
    }

    /**
     * 主界面横滑交接 settle 曲线：起步有柔和初速度（不像纯 Decelerate 起步冲太猛，也不像标准曲线起步肉），
     * 中段平稳推进，尾段像被磁吸住一样精准落位，全程绝不回弹过冲。
     */
    public static TimeInterpolator pagerSettleCurve(float velocityWeight) {
        float vw = Math.max(0f, Math.min(1f, velocityWeight));
        return new android.view.animation.PathInterpolator(0.2f, Math.min(0.9f, 0.6f + vw * 0.2f), 0.22f, 1f);
    }

    /** 超流体胶囊形变包络：t=0 与 t=1 严格为 0（初始/结束绝不瞬跳），运动中段达到峰值液态拉伸。 */
    public static float fluidStretch(float linearProgress) {
        float p = Math.max(0f, Math.min(1f, linearProgress));
        return (float) Math.sin(Math.PI * p) * 0.24f;
    }

    private static void ensureCenterPivot(View v) {
        float w = v.getWidth();
        float h = v.getHeight();
        if (w > 0f && h > 0f) {
            if (v.getPivotX() != w * 0.5f) v.setPivotX(w * 0.5f);
            if (v.getPivotY() != h * 0.5f) v.setPivotY(h * 0.5f);
        }
    }

    // ---------------- 统一缩放 / 形变槽（避免 ViewPropertyAnimator 与 ValueAnimator 抢属性） ----------------

    private static final class ScaleHolder {
        ValueAnimator anim;
        boolean canceled;
        boolean entrance;
    }

    private static ScaleHolder getHolder(View v) {
        Object tag = v.getTag(R.id.tag_motion_scale_anim);
        return tag instanceof ScaleHolder ? (ScaleHolder) tag : null;
    }

    static void cancelScaleAnim(View v) {
        ScaleHolder h = getHolder(v);
        if (h != null && h.anim != null) {
            if (h.entrance) {
                // 入场动画被按压等交互打断时，内容立即恢复正常位置/不透明，由新交互自然接管缩放
                h.canceled = true;
                v.setAlpha(1f);
                v.setTranslationY(0f);
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
            h.anim.cancel();
            if (getHolder(v) == h) v.setTag(R.id.tag_motion_scale_anim, null);
        }
    }

    public static void animateScale(View v, float targetScale, long duration, TimeInterpolator interp) {
        animateScaleFrom(v, v.getScaleX(), targetScale, duration, interp);
    }

    private static void animateScaleFrom(final View v, float startScale, final float targetScale,
                                         long duration, final TimeInterpolator interp) {
        if (v == null) return;
        v.animate().cancel();
        cancelScaleAnim(v);
        if (!animationsEnabled(v.getContext())) {
            v.setScaleX(targetScale);
            v.setScaleY(targetScale);
            return;
        }
        ensureCenterPivot(v);
        final ScaleHolder h = new ScaleHolder();
        ValueAnimator a = ValueAnimator.ofFloat(startScale, targetScale);
        a.setDuration(duration);
        a.setInterpolator(interp != null ? interp : EMPHASIZED);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (h.canceled) return;
                ensureCenterPivot(v);
                float s = (Float) animation.getAnimatedValue();
                v.setScaleX(s);
                v.setScaleY(s);
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (getHolder(v) == h) {
                    v.setTag(R.id.tag_motion_scale_anim, null);
                    if (!h.canceled) {
                        v.setScaleX(targetScale);
                        v.setScaleY(targetScale);
                    }
                }
            }
        });
        h.anim = a;
        v.setTag(R.id.tag_motion_scale_anim, h);
        a.start();
    }

    /**
     * 按键弹性反馈（超流体细节）：
     * - 按压缩小、松手物理弹簧归 1；
     * - 手指在屏幕上滑出按钮范围时提前柔和回弹，未抬手又滑回按钮内时再次柔和按下（物理可预期感）；
     * - 多指场景追踪主手指（POINTER_UP 切到剩余手指或回弹），绝不卡死在 0.96。
     */
    public static void pressFeedback(final View v, final float scaleDown) {
        if (v == null || v.getTag(R.id.tag_motion_bound) != null) return;
        v.setTag(R.id.tag_motion_bound, Boolean.TRUE);
        v.setTag(R.id.tag_glow_bound, Boolean.TRUE);
        v.setOnTouchListener(new View.OnTouchListener() {
            int activeId = -1;
            boolean pressedDown = false;

            private void glowPressStart(View view, MotionEvent ev) {
                if (view.getBackground() instanceof GlassDrawable) {
                    GlassDrawable gd = (GlassDrawable) view.getBackground();
                    gd.setTouchPoint(ev.getX(), ev.getY());
                    gd.pulseAt(ev.getX(), ev.getY());
                }
            }

            private void glowMove(View view, MotionEvent ev, int idx) {
                if (view.getBackground() instanceof GlassDrawable) {
                    ((GlassDrawable) view.getBackground()).setTouchPoint(ev.getX(idx), ev.getY(idx));
                }
            }

            private void glowRelease(View view) {
                if (view.getBackground() instanceof GlassDrawable) {
                    ((GlassDrawable) view.getBackground()).setTouchPoint(-9999f, -9999f);
                }
            }

            @Override
            public boolean onTouch(View view, MotionEvent ev) {
                if (!view.isClickable()) return false;
                int a = ev.getActionMasked();
                switch (a) {
                    case MotionEvent.ACTION_DOWN:
                        activeId = ev.getPointerId(0);
                        pressedDown = true;
                        glowPressStart(view, ev);
                        animateScaleFrom(view, view.getScaleX(), scaleDown, 170, EMPHASIZED);
                        break;
                    case MotionEvent.ACTION_POINTER_DOWN:
                        if (pressedDown) {
                            // 第二根手指落下时立即松开放大回弹，避免多指误触让按钮缩着不动
                            pressedDown = false;
                            activeId = ev.getPointerId(ev.getActionIndex() == 0 ? 1 : 0);
                            animateScale(view, 1f, 260, SPRING);
                        }
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (pressedDown && activeId >= 0) {
                            int idx = ev.findPointerIndex(activeId);
                            if (idx >= 0) {
                                float x = ev.getX(idx);
                                float y = ev.getY(idx);
                                glowMove(view, ev, idx);
                                float slop = dp(view.getContext(), 6f);
                                boolean inside = x >= -slop && x <= view.getWidth() + slop
                                        && y >= -slop && y <= view.getHeight() + slop;
                                if (inside && view.getScaleX() > (scaleDown + 1f) * 0.5f) {
                                    animateScale(view, scaleDown, 150, EMPHASIZED);
                                } else if (!inside && view.getScaleX() < 0.992f) {
                                    animateScale(view, 1f, 220, EMPHASIZED);
                                }
                            }
                        }
                        break;
                    case MotionEvent.ACTION_POINTER_UP:
                        if (activeId == ev.getPointerId(ev.getActionIndex())) {
                            int remain = ev.getActionIndex() == 0 ? 1 : 0;
                            if (remain < ev.getPointerCount()) {
                                activeId = ev.getPointerId(remain);
                            }
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        activeId = -1;
                        glowRelease(view);
                        if (pressedDown || a == MotionEvent.ACTION_CANCEL) {
                            animateScale(view, 1f, a == MotionEvent.ACTION_UP ? 380 : 300, LIQUID_SPRING);
                        }
                        pressedDown = false;
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
        attachGlowTracking(v);
    }

    public static void pressFeedback(View v) {
        pressFeedback(v, 0.96f);
    }

    /** 卡片/胶囊容器手势期间触点追踪：手指滑动时光晕跟着指尖走，离开留白晕淡出不闪烁。 */
    public static void attachGlowTracking(final View v) {
        if (v == null || v.getTag(R.id.tag_glow_bound) != null || v.getTag(R.id.tag_motion_bound) != null) return;
        v.setTag(R.id.tag_glow_bound, Boolean.TRUE);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent ev) {
                if (view.getBackground() instanceof GlassDrawable) {
                    GlassDrawable gd = (GlassDrawable) view.getBackground();
                    int a = ev.getActionMasked();
                    if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
                        gd.setTouchPoint(ev.getX(), ev.getY());
                    } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                        gd.setTouchPoint(-9999f, -9999f);
                    }
                }
                return false;
            }
        });
    }

    // ---------------- 入场 / 强调动画 ----------------

    /** 编辑页表单分组卡首次入场：柔和上浮 + 微缩放，alpha 从 0.3 起避免“先空后蹦”，被触摸打断立即归位不打架。 */
    public static void staggerIn(final View v, int index, long delayMs) {
        if (v == null) return;
        v.animate().cancel();
        cancelScaleAnim(v);
        long itemDelay = Math.max(0L, delayMs) + (long) Math.min(Math.max(index, 0), 6) * 26L;
        if (!animationsEnabled(v.getContext())) {
            resetVisualState(v);
            return;
        }
        ensureCenterPivot(v);
        final float startY = dp(v.getContext(), 14f);
        final float startScale = 0.975f;
        final float duration = 360f;
        final long totalDur = itemDelay + (long) duration + 20L;

        final ScaleHolder h = new ScaleHolder();
        h.entrance = true;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(totalDur);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (h.canceled) return;
                ensureCenterPivot(v);
                float elapsed = animation.getAnimatedFraction() * totalDur;
                float local = Math.max(0f, Math.min(1f, (elapsed - (itemDelay)) / duration));
                float e = EMPHASIZED.getInterpolation(local);
                v.setAlpha(0.3f + 0.7f * e);
                v.setTranslationY(startY * (1f - e));
                float s = startScale + (1f - startScale) * e;
                v.setScaleX(s);
                v.setScaleY(s);
            }
        });
        // 初始帧立即给出柔和微沉状态，不做 alpha=0 空窗
        v.setAlpha(0.3f);
        v.setTranslationY(startY);
        v.setScaleX(startScale);
        v.setScaleY(startScale);
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (getHolder(v) == h) {
                    v.setTag(R.id.tag_motion_scale_anim, null);
                    resetVisualState(v);
                }
            }
        });
        h.anim = a;
        v.setTag(R.id.tag_motion_scale_anim, h);
        a.start();
    }

    public static void tabSwitchIn(View v, float fromX, float fromY) {
        if (v == null) return;
        v.animate().cancel();
        cancelScaleAnim(v);
        if (!animationsEnabled(v.getContext())) {
            resetVisualState(v);
            return;
        }
        v.setAlpha(0.45f);
        v.setTranslationX(fromX);
        v.setTranslationY(fromY);
        v.animate().alpha(1f).translationX(0f).translationY(0f)
                .setDuration(280).setInterpolator(EMPHASIZED).start();
    }

    public static void pop(View v) {
        if (v == null) return;
        float from = v.getScaleX();
        if (from < 0.6f || from > 1.4f) from = 1f;
        runScaleCurve(v, from, 0.9f, 1.12f, 1.0f, 380);
    }

    public static void confirmPulse(View v) {
        if (v == null) return;
        float from = v.getScaleX();
        if (from < 0.6f || from > 1.4f) from = 1f;
        runScaleCurve(v, from, 0.95f, 1.06f, 1.0f, 440);
    }

    private static void runScaleCurve(final View v, final float start, final float dip, final float peak,
                                      final float end, long durationMs) {
        if (v == null) return;
        v.animate().cancel();
        cancelScaleAnim(v);
        if (!animationsEnabled(v.getContext())) {
            ensureCenterPivot(v);
            v.setScaleX(end);
            v.setScaleY(end);
            return;
        }
        ensureCenterPivot(v);
        final ScaleHolder h = new ScaleHolder();
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(durationMs);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (h.canceled) return;
                ensureCenterPivot(v);
                float t = animation.getAnimatedFraction();
                float s;
                if (t < 0.22f) {
                    float k = t / 0.22f;
                    s = start + (dip - start) * (1f - (1f - k) * (1f - k));
                } else if (t < 0.62f) {
                    float k = (t - 0.22f) / 0.40f;
                    float e = EMPHASIZED.getInterpolation(k);
                    s = dip + (peak - dip) * e;
                } else {
                    float k = (t - 0.62f) / 0.38f;
                    // 末段从 peak 柔和衰减回 end，严格保证 t=1 精确为 end
                    float e = 1f - (float) Math.pow(1f - k, 3);
                    s = peak + (end - peak) * e;
                }
                v.setScaleX(s);
                v.setScaleY(s);
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (getHolder(v) == h) {
                    v.setTag(R.id.tag_motion_scale_anim, null);
                    v.setScaleX(end);
                    v.setScaleY(end);
                }
            }
        });
        h.anim = a;
        v.setTag(R.id.tag_motion_scale_anim, h);
        // 同步把首帧写入为起点，避免 startDelay 期属性未初始化
        a.start();
    }

    public static void resetVisualState(View v) {
        if (v == null) return;
        cancelScaleAnim(v);
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationX(0f);
        v.setTranslationY(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setRotationX(0f);
        v.setRotationY(0f);
    }

    /**
     * 详情页分组错落入场（重写为统一单时间轴波前动画）：
     * 修复旧实现“先把所有子项 alpha 置 0 再逐个延迟淡入 → 首屏先空一下、随后卡片凭空蹦出”的问题。
     * 新实现首帧即为 alpha=0.28 的柔和浮现，子项按波次依次平滑滑到精确终态，任意取消均落准 alpha=1。
     */
    @SuppressWarnings("unchecked")
    public static void staggerChildrenIn(ViewGroup group, final long baseDelayMs, final long stepMs) {
        if (group == null) return;
        Object oldTag = group.getTag(R.id.tag_group_stagger_anim);
        if (oldTag instanceof ValueAnimator) {
            ((ValueAnimator) oldTag).cancel();
        }
        final List<View> views = new ArrayList<View>();
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            if (c != null) views.add(c);
        }
        if (views.isEmpty()) return;
        if (!animationsEnabled(group.getContext())) {
            for (View v : views) resetVisualState(v);
            return;
        }
        final float startY = dp(group.getContext(), 13f);
        final float depthStep = dp(group.getContext(), 1.8f);
        final float startScale = 0.974f;
        final float itemDur = 430f;
        int maxIdx = Math.min(views.size() - 1, 8);
        final long totalDur = baseDelayMs + maxIdx * Math.max(0L, stepMs) + (long) itemDur + 40L;

        for (int i = 0; i < views.size(); i++) {
            View v = views.get(i);
            v.animate().cancel();
            ensureCenterPivot(v);
            v.setAlpha(0.28f);
            v.setTranslationY(startY + Math.min(i, 8) * depthStep);
            v.setScaleX(startScale);
            v.setScaleY(startScale);
        }
        final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(totalDur);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float elapsed = animation.getAnimatedFraction() * totalDur;
                for (int i = 0; i < views.size(); i++) {
                    View v = views.get(i);
                    if (v == null) continue;
                    float delay = baseDelayMs + (long) Math.min(i, 8) * Math.max(0L, stepMs);
                    float local = Math.max(0f, Math.min(1f, (elapsed - delay) / itemDur));
                    float ea = EASE_OUT.getInterpolation(local);
                    float ep = LIQUID_SPRING.getInterpolation(local);
                    ensureCenterPivot(v);
                    v.setAlpha(0.28f + 0.72f * ea);
                    // 视差位移用液态弹簧收尾（t=1 精确为 0），缩放用平滑缓动避免字号微闪
                    float sY0 = startY + Math.min(i, 8) * depthStep;
                    float ty = sY0 * (1f - ep);
                    v.setTranslationY(Math.abs(ty) < 0.02f && local >= 1f ? 0f : ty);
                    float s = startScale + (1f - startScale) * ea;
                    v.setScaleX(s);
                    v.setScaleY(s);
                }
            }
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                for (View v : views) resetVisualState(v);
                if (group.getTag(R.id.tag_group_stagger_anim) == anim) {
                    group.setTag(R.id.tag_group_stagger_anim, null);
                }
            }
        });
        group.setTag(R.id.tag_group_stagger_anim, anim);
        anim.start();
    }

    /** 详情页底部操作栏首次入场：温和浮起，不整段透明空等。 */
    public static void bottomBarEntrance(View bar, long delayMs) {
        if (bar == null) return;
        bar.animate().cancel();
        if (!animationsEnabled(bar.getContext())) {
            resetVisualState(bar);
            return;
        }
        float ty = dp(bar.getContext(), 14f);
        bar.setAlpha(0.5f);
        bar.setTranslationY(ty);
        bar.animate().alpha(1f).translationY(0f)
                .setStartDelay(Math.max(0L, delayMs))
                .setDuration(360)
                .setInterpolator(EASE_OUT)
                .start();
    }

    /**
     * 详情页无拉伸文字的一镜到底展开：
     * - target 内容层采用等比缩放（scaleX == scaleY），绝不把文字压扁拉长；
     * - 同时在底层铺一块共享「圆角玻璃展开底板」从被点击卡片的精确位置/宽高展开到详情区域，提供“卡片变成整页”的连续空间感；
     * - 结束后移除底板并将所有属性精确归 1/0；取消时也完整清理，绝不留残影板。
     */
    public static void morphFromRect(final View contentRoot, final View target, final Rect srcOnWindow) {
        if (target == null || contentRoot == null || srcOnWindow == null) return;
        if (!animationsEnabled(target.getContext())) {
            resetVisualState(target);
            return;
        }
        // 等首帧布局完成后取准确宽高与屏幕坐标（Robolectric idleFor 也会完整执行 post）
        target.post(new Runnable() {
            @Override
            public void run() {
                runMorphNow(contentRoot, target, srcOnWindow);
            }
        });
    }

    private static void runMorphNow(final View contentRoot, final View target, final Rect srcOnWindow) {
        if (!animationsEnabled(target.getContext())) {
            resetVisualState(target);
            return;
        }
        float tw = target.getWidth() > 0f ? target.getWidth()
                : Math.max(dp(target.getContext(), 280), target.getResources().getDisplayMetrics().widthPixels);
        float th = target.getHeight() > 0f ? target.getHeight()
                : Math.max(dp(target.getContext(), 400), target.getResources().getDisplayMetrics().heightPixels - dp(target.getContext(), 130));
        float sw = Math.max(1f, srcOnWindow.width());
        float sh = Math.max(1f, srcOnWindow.height());

        final float rawStartScale = Math.min(sw / tw, sh / th);
        final float startScale = Math.max(0.2f, Math.min(1f, rawStartScale));

        // 计算目标左上角与中心相对 src 的位移（窗口坐标）
        final int[] tLoc = new int[2];
        target.getLocationInWindow(tLoc);
        final float targetLeft = tLoc[0];
        final float targetTop = tLoc[1];
        final float dx = srcOnWindow.centerX() - (targetLeft + tw * 0.5f);
        final float dy = srcOnWindow.centerY() - (targetTop + th * 0.5f);

        // 共享圆角玻璃展开底板：放进 contentRoot（FrameLayout）内，位于极光层之上、内容层之下
        final ViewGroup host = contentRoot instanceof FrameLayout ? (FrameLayout) contentRoot
                : (contentRoot.getParent() instanceof FrameLayout ? (FrameLayout) contentRoot.getParent() : null);
        final View plate = new View(target.getContext());
        plate.setClickable(false);
        plate.setFocusable(false);
        plate.setBackground(GlassDrawable.solidCard(target.getContext(), new Palette(target.getContext()), 22));
        plate.setAlpha(0.95f);
        plate.setPivotX(0f);
        plate.setPivotY(0f);

        if (host != null) {
            // 找到 target 在 host 中的顶层祖先，把底板插在它正下方（即极光之上、UI 内容之下）
            View topChild = target;
            while (topChild.getParent() != host && topChild.getParent() instanceof View) {
                topChild = (View) topChild.getParent();
            }
            int insertIdx = host.indexOfChild(topChild);
            if (insertIdx < 0) insertIdx = Math.max(0, host.getChildCount() - 1);
            host.addView(plate, insertIdx, new FrameLayout.LayoutParams(Math.round(tw), Math.round(th)));
        }
        final int[] hostLoc = new int[2];
        final int[] plateSelfLoc = new int[2];
        if (host != null) {
            host.getLocationInWindow(hostLoc);
            plate.getLocationInWindow(plateSelfLoc);
        }
        // 底板未平移时窗口左上角位置
        final float plateBaseWinX = host != null ? plateSelfLoc[0] - plate.getTranslationX() : targetLeft;
        final float plateBaseWinY = host != null ? plateSelfLoc[1] - plate.getTranslationY() : targetTop;

        target.animate().cancel();
        target.setPivotX(tw * 0.5f);
        target.setPivotY(th * 0.5f);
        final float startAlpha = 0.55f;

        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(440);
        a.setInterpolator(pagerSettleCurve(0.1f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = animation.getAnimatedFraction();
                float remain = 1f - t;
                float s = startScale + (1f - startScale) * t;
                // 内容层等比缩放 + 平滑位移 + 温和淡入，文字线条零非等比形变
                target.setScaleX(s);
                target.setScaleY(s);
                target.setTranslationX(dx * remain);
                target.setTranslationY(dy * remain);
                target.setAlpha(startAlpha + (1f - startAlpha) * Math.min(1f, t * 1.8f));

                if (host != null && plate.getParent() != null) {
                    float pw = sw + (tw - sw) * t;
                    float ph = sh + (th - sh) * t;
                    float plx = srcOnWindow.left + (targetLeft - srcOnWindow.left) * t;
                    float ply = srcOnWindow.top + (targetTop - srcOnWindow.top) * t;
                    plate.setTranslationX(plx - plateBaseWinX);
                    plate.setTranslationY(ply - plateBaseWinY);
                    plate.setScaleX(pw / tw);
                    plate.setScaleY(ph / th);
                    plate.setAlpha(0.95f * (1f - Math.max(0f, (t - 0.5f) / 0.5f)));
                }
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cleaned = false;
            private void cleanup() {
                if (cleaned) return;
                cleaned = true;
                resetVisualState(target);
                if (plate.getParent() instanceof ViewGroup) {
                    ((ViewGroup) plate.getParent()).removeView(plate);
                }
            }
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                cleanup();
            }
            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                cleanup();
            }
        });
        a.start();
    }

    public static void bindGridItemMotion(AbsListView list) {
        if (list == null) return;
        list.setOnTouchListener(new View.OnTouchListener() {
            private final boolean[] dragging = new boolean[1];
            private final View[] pressed = new View[1];
            private final float[] downXY = new float[2];
            private int activeId = -1;

            // 微 3D 捏持倾斜状态（单帧时钟驱动，仅在按压/回正期间运行，归零自动停表）
            private View tiltView;
            private float curRX, curRY, targetRX, targetRY;
            private ValueAnimator tiltTicker;

            private void stopTiltTicker() {
                if (tiltTicker != null) {
                    tiltTicker.cancel();
                    tiltTicker = null;
                }
            }

            private void setTiltImmediate(View target, float rx, float ry) {
                if (target == null) return;
                stopTiltTicker();
                tiltView = target;
                targetRX = curRX = rx;
                targetRY = curRY = ry;
                target.setCameraDistance(dp(target.getContext(), 1400f));
                target.setRotationX(rx);
                target.setRotationY(ry);
                if (rx == 0f && ry == 0f) tiltView = null;
            }

            private void animateTiltTo(View target, float rx, float ry) {
                if (target == null) return;
                if (!animationsEnabled(target.getContext())) {
                    setTiltImmediate(target, rx, ry);
                    return;
                }
                if (tiltView != null && tiltView != target) {
                    // 切换按压到新卡片：先把旧卡片角度立即归零，杜绝跨卡残留歪斜
                    tiltView.setRotationX(0f);
                    tiltView.setRotationY(0f);
                }
                tiltView = target;
                targetRX = rx;
                targetRY = ry;
                target.setCameraDistance(dp(target.getContext(), 1400f));
                if (targetRX == 0f && targetRY == 0f && Math.abs(curRX) < 0.05f && Math.abs(curRY) < 0.05f) {
                    curRX = 0f;
                    curRY = 0f;
                    target.setRotationX(0f);
                    target.setRotationY(0f);
                    tiltView = null;
                    stopTiltTicker();
                    return;
                }
                if (tiltTicker != null && tiltTicker.isRunning()) return;
                stopTiltTicker();
                tiltTicker = ValueAnimator.ofFloat(0f, 1f);
                tiltTicker.setDuration(16);
                tiltTicker.setRepeatCount(ValueAnimator.INFINITE);
                tiltTicker.setInterpolator(new LinearInterpolator());
                tiltTicker.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator animation) {
                        View tv = tiltView;
                        if (tv == null) {
                            stopTiltTicker();
                            return;
                        }
                        curRX += (targetRX - curRX) * 0.34f;
                        curRY += (targetRY - curRY) * 0.34f;
                        if (Math.abs(targetRX - curRX) < 0.03f && Math.abs(targetRY - curRY) < 0.03f) {
                            curRX = targetRX;
                            curRY = targetRY;
                        }
                        if (Math.abs(curRX) < 0.015f && targetRX == 0f) curRX = 0f;
                        if (Math.abs(curRY) < 0.015f && targetRY == 0f) curRY = 0f;
                        tv.setRotationX(curRX);
                        tv.setRotationY(curRY);
                        if (targetRX == 0f && targetRY == 0f && curRX == 0f && curRY == 0f) {
                            tv.setRotationX(0f);
                            tv.setRotationY(0f);
                            tiltView = null;
                            stopTiltTicker();
                        }
                    }
                });
                tiltTicker.start();
            }

            private void computeTiltFor(float x, float y, View c, float[] out) {
                float w = Math.max(1f, c.getWidth());
                float h = Math.max(1f, c.getHeight());
                float localX = x - c.getLeft();
                float localY = y - c.getTop();
                float nx = Math.max(-1f, Math.min(1f, (localX - w * 0.5f) / (w * 0.5f)));
                float ny = Math.max(-1f, Math.min(1f, (localY - h * 0.5f) / (h * 0.5f)));
                // 按哪里哪里略沉：右倾为正（右边缘向屏幕内压低），下按为正（下边缘压低）
                out[0] = -ny * 2.1f; // rotationX（上按后仰、下按压沉）
                out[1] = nx * 2.5f;  // rotationY（左按右抬、右按左抬）
            }

            private void releasePressed(boolean spring) {
                if (pressed[0] != null) {
                    animateScale(pressed[0], 1f, spring ? 380 : 240, spring ? LIQUID_SPRING : EMPHASIZED);
                    pressed[0] = null;
                }
                if (tiltView != null) animateTiltTo(tiltView, 0f, 0f);
            }

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                AbsListView lv = (AbsListView) v;
                int a = ev.getActionMasked();
                switch (a) {
                    case MotionEvent.ACTION_DOWN: {
                        activeId = ev.getPointerId(0);
                        downXY[0] = ev.getX();
                        downXY[1] = ev.getY();
                        dragging[0] = false;
                        View hit = null;
                        // 精确按 x+y 二维坐标命中（修复旧实现只比 y 导致 2 列网格点右列却缩放左列卡片的 Bug）
                        for (int i = 0; i < lv.getChildCount(); i++) {
                            View c = lv.getChildAt(i);
                            if (ev.getX() >= c.getLeft() && ev.getX() <= c.getRight()
                                    && ev.getY() >= c.getTop() && ev.getY() <= c.getBottom()) {
                                hit = c;
                                break;
                            }
                        }
                        if (hit != null) {
                            pressed[0] = hit;
                            ensureCenterPivot(hit);
                            animateScale(hit, 0.97f, 160, EMPHASIZED);
                            float[] rot = new float[2];
                            computeTiltFor(ev.getX(), ev.getY(), hit, rot);
                            animateTiltTo(hit, rot[0], rot[1]);
                        }
                        break;
                    }
                    case MotionEvent.ACTION_MOVE: {
                        if (activeId >= 0) {
                            int idx = ev.findPointerIndex(activeId);
                            float x = idx >= 0 ? ev.getX(idx) : ev.getX();
                            float y = idx >= 0 ? ev.getY(idx) : ev.getY();
                            float slop = ViewConfigurationCompatTouchSlop(v.getContext());
                            if (Math.abs(y - downXY[1]) > slop || Math.abs(x - downXY[0]) > slop * 2f) {
                                dragging[0] = true;
                                releasePressed(true);
                            } else if (pressed[0] != null && !dragging[0]) {
                                float[] rot = new float[2];
                                computeTiltFor(x, y, pressed[0], rot);
                                if (tiltView == pressed[0]) {
                                    targetRX = rot[0];
                                    targetRY = rot[1];
                                }
                            }
                        }
                        if (ev.getPointerCount() > 1) releasePressed(true);
                        break;
                    }
                    case MotionEvent.ACTION_POINTER_UP:
                        if (activeId == ev.getPointerId(ev.getActionIndex())) {
                            int remainIdx = ev.getActionIndex() == 0 ? 1 : 0;
                            if (remainIdx < ev.getPointerCount()) {
                                activeId = ev.getPointerId(remainIdx);
                                downXY[0] = ev.getX(remainIdx);
                                downXY[1] = ev.getY(remainIdx);
                            } else {
                                releasePressed(true);
                            }
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        releasePressed(true);
                        activeId = -1;
                        break;
                    default:
                        break;
                }
                // 始终返回 false：绝不消费事件，原生点击与长按回调完全保留
                return false;
            }
        });
    }

    /**
     * 弹窗液态弹出：窗口只负责淡入（无缩放叠加），由代码驱动内容层 0.92→1 欠阻尼弹簧 + 16dp 上浮 + 0.35→1 柔和淡入。
     * 关闭动画或动画结束/取消时精确落位 alpha=1、scale=1、ty=0。
     */
    public static void dialogLiquidPop(final View decor) {
        if (decor == null) return;
        Object old = decor.getTag(R.id.tag_dialog_pop_anim);
        if (old instanceof ValueAnimator) ((ValueAnimator) old).cancel();
        decor.animate().cancel();
        if (!animationsEnabled(decor.getContext())) {
            resetVisualState(decor);
            return;
        }
        final long dur = 360L;
        final float startAlpha = 0.35f;
        final float startScale = 0.92f;
        final float startY = dp(decor.getContext(), 16f);
        ensureCenterPivot(decor);
        decor.setAlpha(startAlpha);
        decor.setScaleX(startScale);
        decor.setScaleY(startScale);
        decor.setTranslationY(startY);

        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(dur);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = animation.getAnimatedFraction();
                float ea = EASE_OUT.getInterpolation(Math.min(1f, t * 1.35f));
                float ep = LIQUID_SPRING.getInterpolation(t);
                float ey = EASE_OUT.getInterpolation(t);
                ensureCenterPivot(decor);
                decor.setAlpha(startAlpha + (1f - startAlpha) * ea);
                float s = startScale + (1f - startScale) * ep;
                decor.setScaleX(s);
                decor.setScaleY(s);
                decor.setTranslationY(startY * (1f - ey));
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            private void done() {
                resetVisualState(decor);
                if (decor.getTag(R.id.tag_dialog_pop_anim) == a) {
                    decor.setTag(R.id.tag_dialog_pop_anim, null);
                }
            }
            @Override
            public void onAnimationEnd(android.animation.Animator animation) { done(); }
            @Override
            public void onAnimationCancel(android.animation.Animator animation) { done(); }
        });
        decor.setTag(R.id.tag_dialog_pop_anim, a);
        a.start();
    }

    /** 列表滚动时驱动可见卡片 GlassDrawable 的斜向流光相位（玻璃随滚动流淌环境光，零额外动画驻留）。 */
    public static void driveGlassScrollLight(AbsListView list) {
        if (list == null) return;
        int n = list.getChildCount();
        float h = Math.max(1f, list.getHeight() - list.getPaddingTop() - list.getPaddingBottom());
        float topPad = list.getPaddingTop();
        for (int i = 0; i < n; i++) {
            View c = list.getChildAt(i);
            if (c == null) continue;
            if (c.getBackground() instanceof GlassDrawable) {
                float rel = (c.getTop() - topPad) / h;
                rel = Math.max(0f, Math.min(1f, rel));
                ((GlassDrawable) c.getBackground()).setScrollLightPhase(0.1f + rel * 0.8f);
            }
        }
    }

    private static float ViewConfigurationCompatTouchSlop(Context ctx) {
        try {
            return android.view.ViewConfiguration.get(ctx).getScaledTouchSlop();
        } catch (Throwable t) {
            return dp(ctx, 8f);
        }
    }

    public static void bindAmbientTouch(View rootContainer, final AuroraBackdrop backdrop) {
        if (rootContainer == null || backdrop == null) return;
        rootContainer.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                int a = ev.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
                    backdrop.setTouchLight(ev.getRawX(), ev.getRawY(), true);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    backdrop.setTouchLight(ev.getRawX(), ev.getRawY(), false);
                }
                return false;
            }
        });
    }

    /** 流畅回弹复位（用于列表项复用前清理残留缩放置信度）。 */
    public static void hardResetScale(View v) {
        if (v == null) return;
        cancelScaleAnim(v);
        ensureCenterPivot(v);
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setRotationX(0f);
        v.setRotationY(0f);
    }

    /**
     * 液态玻璃分段滑块（用于外观三档开关、编辑页来卡/去卡分段等）：
     * 单个玻璃滑块在四周边框内平滑滑行 + 行进方向体积守恒拉伸，替代静态背景瞬换。
     */
    public static void moveGlassSegmentThumb(final FrameLayout segFrame, final LinearLayout tabs,
                                             final View thumb, final View selected, boolean animate) {
        if (segFrame == null || tabs == null || thumb == null || selected == null) return;
        GlassThumbSync sync = (GlassThumbSync) thumb.getTag(R.id.tag_glass_thumb_ctl);
        if (sync == null) {
            sync = new GlassThumbSync(segFrame, tabs, thumb);
            thumb.setTag(R.id.tag_glass_thumb_ctl, sync);
            segFrame.addOnLayoutChangeListener(sync);
            thumb.addOnLayoutChangeListener(sync);
        }
        sync.goTo(selected, animate);
    }

    private static class GlassThumbSync implements View.OnLayoutChangeListener {
        final FrameLayout frame;
        final LinearLayout row;
        final View thumb;
        View target;
        ValueAnimator anim;
        float fromTx, fromTy;

        GlassThumbSync(FrameLayout frame, LinearLayout row, View thumb) {
            this.frame = frame;
            this.row = row;
            this.thumb = thumb;
        }

        void cancelAnim() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            thumb.setTag(R.id.tag_seg_thumb_anim, null);
        }

        void goTo(View v, boolean animate) {
            target = v;
            cancelAnim();
            placeOrAnimate(animate);
        }

        private void placeOrAnimate(boolean animate) {
            View sel = target;
            if (sel == null) return;
            int w = sel.getWidth(), h = sel.getHeight();
            if (w <= 0 || h <= 0) return; // 尚未 layout，OnLayoutChangeListener 触发时自动落位
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) thumb.getLayoutParams();
            boolean lpChanged = (lp.width != w || lp.height != h);
            if (lpChanged) {
                lp.width = w;
                lp.height = h;
                thumb.setLayoutParams(lp);
            }
            float endX = row.getLeft() + sel.getLeft();
            float endY = row.getTop() + sel.getTop();
            thumb.setVisibility(View.VISIBLE);
            if (!animate || !animationsEnabled(thumb.getContext())) {
                thumb.setTranslationX(endX);
                thumb.setTranslationY(endY);
                thumb.setScaleX(1f);
                thumb.setScaleY(1f);
                thumb.setAlpha(1f);
                thumb.setPivotX(thumb.getWidth() * 0.5f);
                return;
            }
            fromTx = thumb.getTranslationX();
            fromTy = thumb.getTranslationY();
            float dist = Math.abs(endX - fromTx);
            if (dist < 0.5f) {
                thumb.setTranslationX(endX);
                thumb.setTranslationY(endY);
                thumb.setScaleX(1f);
                thumb.setScaleY(1f);
                return;
            }
            final float startX = fromTx;
            final float endXFinal = endX;
            final float endYFinal = endY;
            final float dir = endX >= startX ? 1f : -1f;
            thumb.setPivotX(w * (dir > 0f ? 0.24f : 0.76f));
            thumb.setPivotY(h * 0.5f);
            thumb.setScaleX(1f);
            thumb.setScaleY(1f);
            final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            anim = a;
            a.setDuration(390);
            a.setInterpolator(new LinearInterpolator());
            thumb.setTag(R.id.tag_seg_thumb_anim, a);
            a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    float t = animation.getAnimatedFraction();
                    float e = LIQUID_SPRING.getInterpolation(t);
                    // 前段加速拉伸、后段收束，超调发生在滑行尾声如液滴回吸
                    float stretch = (float) Math.sin(t * Math.PI) * 0.14f;
                    float scX = 1f + stretch;
                    float scY = 1f / scX;
                    thumb.setTranslationX(startX + (endXFinal - startX) * e);
                    thumb.setTranslationY(endYFinal);
                    thumb.setScaleX(t >= 1f ? 1f : scX);
                    thumb.setScaleY(t >= 1f ? 1f : scY);
                }
            });
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                private boolean doneFlag = false;
                private void finish() {
                    if (doneFlag) return;
                    doneFlag = true;
                    if (thumb.getTag(R.id.tag_seg_thumb_anim) == a) {
                        thumb.setTag(R.id.tag_seg_thumb_anim, null);
                    }
                    if (anim == a) anim = null;
                    View tV = target;
                    if (tV != null && tV.getWidth() > 0) {
                        FrameLayout.LayoutParams l2 = (FrameLayout.LayoutParams) thumb.getLayoutParams();
                        if (l2.width != tV.getWidth() || l2.height != tV.getHeight()) {
                            l2.width = tV.getWidth();
                            l2.height = tV.getHeight();
                            thumb.setLayoutParams(l2);
                        }
                        thumb.setTranslationX(row.getLeft() + tV.getLeft());
                        thumb.setTranslationY(row.getTop() + tV.getTop());
                    }
                    thumb.setScaleX(1f);
                    thumb.setScaleY(1f);
                    thumb.setAlpha(1f);
                    thumb.setPivotX(thumb.getWidth() * 0.5f);
                }
                @Override
                public void onAnimationEnd(android.animation.Animator animation) { finish(); }
                @Override
                public void onAnimationCancel(android.animation.Animator animation) { finish(); }
            });
            a.start();
        }

        @Override
        public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
            if (anim == null || !anim.isRunning()) {
                placeOrAnimate(false);
            }
        }
    }
}
