package com.smartlibrary.app.utils;

/** Giá trị LiveData dùng một lần (điều hướng, toast). */
public class Event<T> {
    private final T content;
    private boolean handled;

    public Event(T content) { this.content = content; }

    public T take() {
        if (handled) return null;
        handled = true;
        return content;
    }

    public T peek() { return content; }
}
