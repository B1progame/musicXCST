package de.coulees.B1progame.musicxcst.core;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Who has been told about one jukebox. Reports only changes, so nobody is told twice. */
public final class Listeners {
    private final Set<UUID> told = new HashSet<>();

    public void update(Set<UUID> inRange, Consumer<UUID> entered, Consumer<UUID> left) {
        told.removeIf(id -> {
            if (inRange.contains(id)) {
                return false;
            }
            left.accept(id);
            return true;
        });
        for (UUID id : inRange) {
            if (told.add(id)) {
                entered.accept(id);
            }
        }
    }

    public void forget(UUID id) {
        told.remove(id);
    }

    public Set<UUID> all() {
        return Set.copyOf(told);
    }
}
