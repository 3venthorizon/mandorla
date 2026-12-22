package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/// What a panel shows of its folder while it is filtered. `deep`, if present, takes the place of the folder's own
/// entries, such as everything below it; of these, `matches` decides. Folders in `deep` carry the size of all the
/// files below them. `description` says by what, for people.
public record PanelFilter(Optional<List<FileEntry>> deep, Predicate<FileEntry> matches, String description) {
}
