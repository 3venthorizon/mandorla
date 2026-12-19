package com.devlambda.mandorla.core.update;

/// How the running copy came to this computer, which decides how it can be updated.
public enum Installation {
   /// By the Windows installer, which can install the next version over it.
   WINDOWS_INSTALLER,
   /// From the portable zip, a Linux package or the source: the user updates it.
   OTHER
}
