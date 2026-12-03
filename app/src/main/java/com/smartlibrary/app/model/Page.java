package com.smartlibrary.app.model;

import java.util.Collections;
import java.util.List;

/** Một trang kết quả — khớp {@code page} của Backend (number tính từ 0). */
public final class Page<T> {
    public final List<T> items;
    public final int number;
    public final int size;
    public final long totalElements;
    public final int totalPages;

    public Page(List<T> items, int number, int size, long totalElements, int totalPages) {
        this.items = items == null ? Collections.<T>emptyList() : items;
        this.number = number;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = totalPages;
    }

    public boolean hasNext() { return number + 1 < totalPages; }
}
