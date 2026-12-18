package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.stacks.AEKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Round-robin queue of pending requests with a small "hot" list for the recently fed ones. */
final class SmartPatternQueue {
    private final List<SmartPatternRequest> entries = new ArrayList<>();
    private final Set<SmartPatternRequest> live = identitySet();
    private final Map<SmartPatternRequestKey, SmartPatternRequest> byKey = new HashMap<>();
    private final Map<AEKey, Set<SmartPatternRequest>> byInput = new HashMap<>();
    private final List<SmartPatternRequest> hot = new ArrayList<>();
    private int cursor;

    private static Set<SmartPatternRequest> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    List<SmartPatternRequest> entries() {
        return this.entries;
    }

    List<SmartPatternRequest> hotEntries() {
        return this.hot;
    }

    boolean hasPending() {
        return !this.entries.isEmpty();
    }

    int size() {
        return this.entries.size();
    }

    SmartPatternRequest find(SmartPatternRequestKey key) {
        return this.byKey.get(key);
    }

    boolean contains(SmartPatternRequest request) {
        return this.live.contains(request);
    }

    void add(SmartPatternRequest request) {
        this.entries.add(request);
        this.live.add(request);
        this.byKey.put(request.key(), request);
        for (AEKey key : request.inputKeys()) {
            this.byInput.computeIfAbsent(key, ignored -> identitySet()).add(request);
        }
    }

    Set<SmartPatternRequest> matching(AEKey key) {
        return this.byInput.get(key);
    }

    void clamp() {
        if (this.cursor < 0 || this.cursor >= this.entries.size()) {
            this.cursor = 0;
        }
    }

    void advance() {
        this.cursor = this.entries.isEmpty() ? 0 : (this.cursor + 1) % this.entries.size();
    }

    SmartPatternRequest current() {
        return this.entries.get(this.cursor);
    }

    void rememberHot(SmartPatternRequest request) {
        forgetHot(request);
        this.hot.add(0, request);
        if (this.hot.size() > SmartPatternScheduler.HOT_BUDGET) {
            this.hot.remove(this.hot.size() - 1);
        }
    }

    void forgetHot(SmartPatternRequest request) {
        this.hot.removeIf(candidate -> candidate == request);
    }

    void removeCurrent() {
        remove(current());
    }

    void remove(SmartPatternRequest removed) {
        forgetHot(removed);
        int index = this.entries.indexOf(removed);
        if (index < 0) {
            return;
        }
        this.entries.remove(index);
        this.live.remove(removed);
        for (AEKey key : removed.inputKeys()) {
            Set<SmartPatternRequest> matching = this.byInput.get(key);
            if (matching != null) {
                matching.remove(removed);
                if (matching.isEmpty()) {
                    this.byInput.remove(key);
                }
            }
        }
        if (index < this.cursor) {
            this.cursor--;
        }
        // Two entries share a key only when merging them would have overflowed.
        if (this.byKey.remove(removed.key(), removed)) {
            for (SmartPatternRequest candidate : this.entries) {
                if (candidate.key().equals(removed.key())) {
                    this.byKey.put(candidate.key(), candidate);
                    break;
                }
            }
        }
        clamp();
    }

    void clear() {
        this.entries.clear();
        this.live.clear();
        this.byKey.clear();
        this.byInput.clear();
        this.hot.clear();
        this.cursor = 0;
    }
}
