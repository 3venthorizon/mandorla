# One server per case. The TLS ones refuse a data connection that does not resume the session of the control connection.
#    2121 vsftpd, TLS        2122 vsftpd, plain, 2 connections   2123 vsftpd, plain, 1 connection
#    2124 vsftpd, TLS from the start                             2125 ProFTPD, TLS

vsftpd_on() {
   port=$1
   shift
   printf '%s\n' "listen=YES" "listen_port=$port" "background=NO" "local_enable=YES" "write_enable=YES" \
      "local_umask=022" "anonymous_enable=NO" "seccomp_sandbox=NO" "pasv_enable=YES" \
      "pasv_min_port=$((30000 + (port - 2121) * 10))" "pasv_max_port=$((30009 + (port - 2121) * 10))" \
      "$@" > "/etc/vsftpd-$port.conf"
   vsftpd "/etc/vsftpd-$port.conf" &
}

tls="ssl_enable=YES force_local_logins_ssl=YES force_local_data_ssl=YES require_ssl_reuse=YES ssl_ciphers=HIGH
   rsa_cert_file=/etc/ssl/ftp.crt rsa_private_key_file=/etc/ssl/ftp.key"

# shellcheck disable=SC2086
vsftpd_on 2121 $tls
vsftpd_on 2122 max_per_ip=2
vsftpd_on 2123 max_per_ip=1
# shellcheck disable=SC2086
vsftpd_on 2124 $tls implicit_ssl=YES

cat > /etc/proftpd-test.conf <<'END'
Include /etc/proftpd/modules.conf
LoadModule mod_tls.c
LoadModule mod_site_misc.c
ServerName "test"
ServerType standalone
Port 2125
UseIPv6 off
DelayEngine off
User proftpd
Group nogroup
PassivePorts 30040 30049
AllowOverwrite on
TLSEngine on
TLSRequired on
TLSRSACertificateFile /etc/ssl/ftp.crt
TLSRSACertificateKeyFile /etc/ssl/ftp.key
END
proftpd --nodaemon --config /etc/proftpd-test.conf &
wait
