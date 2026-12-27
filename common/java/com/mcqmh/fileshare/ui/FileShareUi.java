package com.mcqmh.fileshare.ui;

public final class FileShareUi {
    public static final String[] TABS = {"Share", "Get", "Requests"};
    public static int tab = 0;
    public static boolean form = false;
    public static boolean browser = false;
    public static boolean browserPickFolder = false;
    public static String browserPath = "";
    public static String browserSelected = "";
    public static boolean browserAtRoots = false;

    private FileShareUi() {
    }

    public static void reset() {
        tab = 0;
        form = false;
        browser = false;
        browserPickFolder = false;
        browserPath = "";
        browserSelected = "";
        browserAtRoots = false;
    }
}
