package com.devlambda.mandorla.core.fs;

/// The mode bits without the file type, and who the file belongs to. The mode is a number because
/// `PosixFilePermission` lacks setuid, setgid and sticky, and saving through it would silently clear them.
public record UnixAttributes(int mode, String owner, String group) {

   public static final int SPECIAL = 07000;
   private static final int ALL = 07777;

   public UnixAttributes {
      mode &= ALL;
   }

   /// `755`, or `2755` with special bits.
   public String octal() {
      return octal(mode);
   }

   public static String octal(int mode) {
      return String.format((mode & SPECIAL) == 0 ? "%03o" : "%04o", mode);
   }

   /// `rwxr-xr-x`, as `ls` shows it.
   public String symbolic() {
      return symbolic(mode);
   }

   public static String symbolic(int mode) {
      return triple(mode >> 6, (mode & 04000) != 0, 's') + triple(mode >> 3, (mode & 02000) != 0, 's')
            + triple(mode, (mode & 01000) != 0, 't');
   }

   private static String triple(int bits, boolean special, char mark) {
      boolean run = (bits & 1) != 0;
      char last = run ? 'x' : '-';
      if (special) last = run ? mark : Character.toUpperCase(mark);
      return "" + ((bits & 4) != 0 ? 'r' : '-') + ((bits & 2) != 0 ? 'w' : '-') + last;
   }
}
