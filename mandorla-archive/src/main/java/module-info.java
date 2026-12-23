module com.devlambda.mandorla.archive {
   requires transitive com.devlambda.mandorla.core;
   requires org.apache.commons.compress;
   // The builders of Commons Compress come from it.
   requires org.apache.commons.io;
   requires org.tukaani.xz;

   exports com.devlambda.mandorla.archive;
}
