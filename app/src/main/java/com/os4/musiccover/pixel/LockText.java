package com.os4.musiccover.pixel;

import java.util.Locale;

/** The injected views run with SystemUI resources, not the app's R.string IDs. */
enum LockText {
    ZH("封面","收起","打开音乐封面","收起音乐封面","查看通知","收起通知","正在读取歌词…","暂时没有歌词"),
    EN("Cover","Hide","Show album art","Hide album art","Notifications","Collapse","Loading lyrics…","No lyrics available");

    final String cover,hide,showArt,hideArt,notifications,collapse,loading,empty;

    LockText(String cover,String hide,String showArt,String hideArt,String notifications,String collapse,
             String loading,String empty) {
        this.cover=cover; this.hide=hide; this.showArt=showArt; this.hideArt=hideArt;
        this.notifications=notifications; this.collapse=collapse; this.loading=loading; this.empty=empty;
    }

    static LockText choose(String override,String systemTags) {
        for (String tags:new String[]{override,systemTags}) {
            for (String tag:tags.split(",")) {
                String language=Locale.forLanguageTag(tag).getLanguage();
                if ("zh".equals(language)) return ZH;
                if ("en".equals(language)) return EN;
            }
        }
        return ZH; // Match the app's unqualified resources.
    }

    String count(int n) {
        if (n<=0) return notifications;
        String total=n>99 ? "99+" : Integer.toString(n);
        return total+(this==ZH ? " 条通知" : n==1 ? " notification" : " notifications");
    }

    String notificationAction(boolean open,int n) {
        if (this==EN) return open ? "Collapse notifications" : "Show "+(n>0 ? count(n) : "notifications");
        return open ? collapse : n>0 ? "展开"+count(n) : notifications;
    }

    String player(String song,String artist,boolean available) {
        if (this==EN) return song+", "+artist+". Tap the cover or title to expand. Use the right button to play or pause."
                +(available ? " Swipe for notifications." : "");
        return song+"，"+artist+"，点小封面或歌名展开，点右侧按钮播放或暂停"+(available?"，滑动胶囊查看通知":"");
    }
}
