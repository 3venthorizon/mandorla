package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;

/// A row of a panel's list: the header of a group, or an entry with its index among the panel's entries.
sealed interface Row {

   record Header(String label, int count) implements Row {
   }

   record Item(FileEntry entry, int index) implements Row {
   }
}
