package com.tvcontrol.hub;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.view.accessibility.AccessibilityEvent;

/**
 * Lightweight AccessibilityService that:
 *   1. Injects tap gestures for the Phone Gyro Air-Mouse cursor.
 *   2. Watches TYPE_WINDOW_STATE_CHANGED to lock restricted apps behind the Parental PIN.
 * Deliberately does NOT filter remote keys, so Volume hold repeat is never affected.
 */
public class CursorGuardService extends AccessibilityService {

    static volatile CursorGuardService running;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        running = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkgSeq = event.getPackageName();
        if (pkgSeq == null) return;
        String pkg = pkgSeq.toString();
        if (pkg.equals(getPackageName()) || pkg.equals("com.gathin.tvhome")
                || pkg.equals("com.android.systemui") || pkg.equals("com.android.tv.settings")) {
            return;
        }
        if (HubPrefs.hasPin(this) && HubPrefs.lockedPackages(this).contains(pkg)
                && !HubPrefs.isTempUnlocked(this, pkg)) {
            Phone.event(this, "locked");
            Intent lock = new Intent(this, PinLockActivity.class)
                    .putExtra("target_pkg", pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(lock);
        }
    }

    boolean tapAt(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 50);
        GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
        return dispatchGesture(gd, null, null);
    }

    boolean longPressAt(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 650);
        GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
        return dispatchGesture(gd, null, null);
    }

    boolean typeDigitIntoFocused(String digit) {
        if(android.os.Build.VERSION.SDK_INT>=33 && getInputMethod()!=null && getInputMethod().getCurrentInputStarted()){
            android.accessibilityservice.InputMethod.AccessibilityInputConnection connection=getInputMethod().getCurrentInputConnection();
            if(connection!=null){
                connection.commitText(digit,1,null);
                return true;
            }
        }
        android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        android.view.accessibility.AccessibilityNodeInfo focused =
                root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused == null || !focused.isEditable() || focused.isPassword()) {
            for (android.view.accessibility.AccessibilityNodeInfo key:root.findAccessibilityNodeInfosByText(digit)) {
                if (key.isVisibleToUser() && key.isClickable() && (digit.contentEquals(String.valueOf(key.getText()))
                        || digit.contentEquals(String.valueOf(key.getContentDescription())))
                        && key.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
            return false;
        }
        CharSequence existing = focused.getText();
        String text=existing==null || focused.isShowingHintText()?"":existing.toString();
        int start=focused.getTextSelectionStart(),end=focused.getTextSelectionEnd();
        if(start<0 || end<start || end>text.length())start=end=text.length();
        String next=text.substring(0,start)+digit+text.substring(end);
        android.os.Bundle args = new android.os.Bundle();
        args.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next);
        return focused.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    boolean navigate(String direction) {
        int action;
        switch (direction) {
            case "up": action=16; break;
            case "down": action=17; break;
            case "left": action=18; break;
            case "right": action=19; break;
            case "ok": action=20; break;
            default: return false;
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 && performGlobalAction(action)) return true;
        android.view.accessibility.AccessibilityNodeInfo root=getRootInActiveWindow();
        if (root==null) return false;
        android.view.accessibility.AccessibilityNodeInfo node=root.findFocus(1);
        if (node==null) node=root;
        if (action==20) return node.performAction(16);
        int[] dirs={33,130,17,66};
        android.view.accessibility.AccessibilityNodeInfo next=node.focusSearch(dirs[action-16]);
        return next!=null && next.performAction(1);
    }

    boolean sleepTv() {
        return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    boolean goBack() {
        return performGlobalAction(GLOBAL_ACTION_BACK);
    }

    boolean goHome() {
        return performGlobalAction(GLOBAL_ACTION_HOME);
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        if (running == this) running = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        super.onDestroy();
    }
}
