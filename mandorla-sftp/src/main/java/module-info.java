module com.devlambda.mandorla.sftp {
   requires transitive com.devlambda.mandorla.core;
   requires org.apache.sshd.osgi;
   requires org.apache.sshd.sftp;
   // Found by the library when it runs.
   requires org.bouncycastle.provider;
   requires org.slf4j;
   requires org.slf4j.nop;

   exports com.devlambda.mandorla.sftp;
}
