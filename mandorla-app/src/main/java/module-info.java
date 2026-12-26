module com.devlambda.mandorla.app {
   requires com.devlambda.mandorla.archive;
   requires com.devlambda.mandorla.ftp;
   requires com.devlambda.mandorla.sftp;
   requires com.devlambda.mandorla.ui;
   requires java.desktop;

   exports com.devlambda.mandorla.app to javafx.graphics;
}
