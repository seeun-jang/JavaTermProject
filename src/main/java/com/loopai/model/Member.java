package com.loopai.model;

/** Public member fields only. Password hashes never enter table models or UI snapshots. */
public record Member(String id, String name, String email) {
    @Override public String toString() { return name + " (" + id + ")"; }
}
