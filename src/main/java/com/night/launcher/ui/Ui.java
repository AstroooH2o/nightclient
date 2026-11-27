package com.night.launcher.ui;

public interface Ui {
    void toast(String message);

    void status(String message);

    void progress(double pct);

    void refreshInstances();
}
