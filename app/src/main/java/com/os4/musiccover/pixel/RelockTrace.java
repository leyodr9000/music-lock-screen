package com.os4.musiccover.pixel;

import java.util.ArrayDeque;

/** Analyze a single wake cycle at a time. Keep observations separate from rendering. */
final class RelockTrace {
    record Sample(int hostId, boolean screenOn, String locked, String scene, boolean attached,
                  boolean closed, boolean rootShown, int draws, int frames,
                  String decision, String gate, boolean mounted, boolean shown,
                  boolean button, String media) {
        String describe() {
            return " host="+hostId+" on="+screenOn+" locked="+locked+" scene="+scene+" attached="+attached
                    +" closed="+closed+" root="+rootShown+" draw="+draws+" pre="+frames
                    +" last="+decision+" gate="+gate+" mounted="+mounted+" shown="+shown+" button="+button+" "+media;
        }
    }

    private final ArrayDeque<String> history=new ArrayDeque<>();
    private final ArrayDeque<String> layouts=new ArrayDeque<>();
    private final long start;
    private int cycle;
    private boolean afterUnlock, tracking, wakeAfterUnlock;
    private Sample baseline, previous;
    private long previousTime;
    private int confirmedCycle;
    private String confirmed;
    private String analysis="尚未记录到再次亮屏。请先解锁，再锁屏、亮屏并停留 5 秒。";

    RelockTrace(long start) { this.start=start; }

    void log(long now,String event) {
        if (history.size()>=96) history.removeFirst();
        history.addLast("+"+(now-start)+"ms "+event);
    }

    void layout(long now,String detail) {
        if (layouts.size()>=24) layouts.removeLast();
        layouts.addFirst("+"+(now-start)+"ms layout#"+cycle+" "+detail);
    }

    void begin(long now,Sample sample) {
        cycle++;
        log(now,"wake#"+cycle+" afterUnlock="+afterUnlock+sample.describe());
        tracking=true;
        wakeAfterUnlock=afterUnlock;
        afterUnlock=false;
        previous=null;
        baseline=sample;
        analysis="亮屏后还没有两次可比较的锁屏采样。请在锁屏停留 5 秒。";
    }

    void end(long now,boolean unlocked) {
        if (unlocked) afterUnlock=true;
        tracking=false;
        log(now,unlocked ? "user-present" : "screen-off");
    }

    void observe(long now,Sample sample) {
        if (!tracking) return;
        log(now,"sample#"+cycle+sample.describe());
        if (previous!=null && now-previousTime>=600) {
            analysis=compare(baseline,previous,sample);
            if (stableLock(previous,sample)) {
                confirmedCycle=cycle;
                confirmed=analysis;
            }
        }
        previous=sample;
        previousTime=now;
    }

    private static boolean stableLock(Sample a,Sample b) {
        return a.screenOn && b.screenOn && "yes".equals(a.locked) && "yes".equals(b.locked)
                && a.hostId==b.hostId && "lock".equals(a.scene) && "lock".equals(b.scene)
                && a.decision.equals(b.decision) && a.gate.equals(b.gate)
                && a.attached==b.attached && a.closed==b.closed && a.rootShown==b.rootShown
                && a.mounted==b.mounted;
    }

    private static String compare(Sample start,Sample a,Sample b) {
        if (!a.screenOn || !b.screenOn || !"yes".equals(a.locked) || !"yes".equals(b.locked))
            return "两次采样未同时确认亮屏和锁定，无法判断。";
        if (a.hostId!=b.hostId) return "两次采样之间模块更换了窗口绑定，暂时无法判断。";
        if (!a.attached && !b.attached) return "两次采样时模块跟踪的窗口均未挂载。";
        if (a.attached && b.attached && a.closed && b.closed)
            return "窗口已挂载，但两次采样时模块监听均已关闭。";
        if (!a.attached || !b.attached || a.closed || b.closed) return "窗口状态变化中，需要再测一次。";
        if (!a.rootShown && !b.rootShown) return "两次采样时系统窗口均不可见。";
        if (a.rootShown!=b.rootShown) return "两次采样时窗口可见性不同，暂时无法判断。";
        if (b.draws>a.draws && b.frames==a.frames)
            return "窗口仍在绘制，但模块的绘制前回调计数没有增加。";
        if (b.frames<=start.frames) return "亮屏后未记录到新的绘制前回调，无法确定原因。";
        if (!a.scene.equals(b.scene) || !a.decision.equals(b.decision))
            return "两次采样结果不同，暂时无法确认稳定状态。";
        if ("overlay".equals(b.scene) || "other".equals(b.scene) || "transition".equals(b.scene))
            return "两次采样时系统场景均非独立静止锁屏，场景为 "+b.scene+"。";
        if (a.mounted!=b.mounted) return "两次采样之间封面或入口挂载状态有变化。";
        if (!a.mounted && !b.mounted) return "模块的封面或入口已脱离窗口。";
        if ("shown".equals(b.decision) || "shown-by-label".equals(b.decision)) {
            if (a.shown && b.shown) return "模块报告已展开，封面视图标记为可见。实际显示需结合截图核对。";
            return "模块报告已展开，但两次采样未确认封面视图持续可见。";
        }
        if ("collapsed".equals(b.decision)) return a.button && b.button
                ? "封面处于收起状态，两次采样时展开按钮均标记为可见。"
                : "封面处于收起状态，未确认展开按钮持续可见。";
        if (stableLock(a,b) && "fading-away".equals(b.gate) && b.gate.equals(b.decision))
            return "系统已处于锁屏，淡出标记仍在拦截封面（fading-away）。";
        if ("lock".equals(b.scene) && b.decision.equals(b.gate) && a.gate.equals(b.gate))
            return "系统场景为锁屏，但模块被以下条件拦截："+b.gate+"。";
        return switch (b.decision) {
            case "no-lock-media" -> "模块没有保留任何锁屏媒体绑定。";
            case "no-layout", "detached" -> "播放卡的布局坐标不可用或已脱离窗口。";
            case "no-page" -> "未确认当前播放卡页码或卡片类型。";
            case "no-identity" -> "未获取到可匹配的播放卡标识。";
            case "read-failed" -> "读取系统播放卡时出现异常。";
            case "no-composition", "no-carousel" -> "未获取到锁屏媒体轮播组件。";
            case "no-bounds", "layout" -> "锁屏播放卡的布局未通过模块检查。";
            case "media-hidden" -> "系统媒体可见性检查未通过。";
            case "session" -> "播放卡尚未匹配到可用的媒体会话。";
            case "no-content" -> "没有可供展示的封面或歌词。";
            case "shade" -> "模块检测到通知面板或快捷设置展开。";
            default -> "两次采样中模块最后的显示判定均为 "+b.decision+"。";
        };
    }

    String snapshot() {
        String context=cycle==0 ? "" : wakeAfterUnlock ? "（解锁后亮屏）" : "（未记录到此前解锁）";
        String prior=confirmed==null || confirmedCycle==cycle && confirmed.equals(analysis)
                ? "" : "最近稳定锁屏 #"+confirmedCycle+"  "+confirmed+"\n";
        String positions=layouts.isEmpty() ? "" : String.join("\n",layouts)+"\n";
        return prior+"本地分析 #"+cycle+context+"  "+analysis+"\n"+positions+String.join("\n",history);
    }
}
