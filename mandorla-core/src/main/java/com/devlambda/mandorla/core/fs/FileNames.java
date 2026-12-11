package com.devlambda.mandorla.core.fs;

/**
 * Rules for a single file or folder name typed by the user.
 */
public final class FileNames {

   private FileNames() {
   }

   /** A name is valid when it is not blank, is not "." or "..", and contains no path separator. */
   public static boolean isValid(String name) {
      return !name.isBlank() && !name.contains("/") && !name.contains("\\") && !".".equals(name) && !"..".equals(name);
   }
}
