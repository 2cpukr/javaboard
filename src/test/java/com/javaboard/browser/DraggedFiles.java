package com.javaboard.browser;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import java.nio.file.Path;

/** Files dragged from the desktop over the page: Chrome gives them to it as it does when a person holds them. */
final class DraggedFiles {

    private final CDPSession session;
    private final JsonObject held = new JsonObject();

    DraggedFiles(Page page, Path... files) {
        session = page.context().newCDPSession(page);
        var paths = new JsonArray();
        for (var file : files) {
            paths.add(file.toAbsolutePath().toString());
        }
        held.add("items", new JsonArray());
        held.add("files", paths);
        held.addProperty("dragOperationsMask", 1);
    }

    /** Holds them over the place, which is in sight. */
    void holdOver(Locator place) {
        send("dragEnter", place);
        send("dragOver", place);
    }

    void dropOn(Locator place) {
        holdOver(place);
        send("drop", place);
    }

    /** Takes them off the window again, over its left edge. */
    void leave() {
        send("dragOver", -5, 50);
    }

    private void send(String type, Locator place) {
        var box = place.boundingBox();
        send(type, box.x + box.width / 2, box.y + Math.min(box.height / 2, 20));
    }

    private void send(String type, double x, double y) {
        var event = new JsonObject();
        event.addProperty("type", type);
        event.addProperty("x", x);
        event.addProperty("y", y);
        event.add("data", held);
        session.send("Input.dispatchDragEvent", event);
    }
}
