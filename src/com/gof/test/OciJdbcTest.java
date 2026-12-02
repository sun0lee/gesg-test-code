package com.gof.test;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;

public class OciJdbcTest {
    public static void main(String[] args) {
        String walletDir = "C:/OCI/Wallet_TESTDB20240805";

        // 1) IPv6 우선 접속으로 인한 ACL 불일치 방지
        System.setProperty("java.net.preferIPv4Stack", "true");
        // 2) ojdbc.properties 내 ${TNS_ADMIN} 치환 보장
        System.setProperty("oracle.net.tns_admin", walletDir);

        System.out.println("cwallet.sso 존재: " + new File(walletDir, "cwallet.sso").exists());

//        String[] classes = {
//            "oracle.jdbc.OracleDriver",
//            "oracle.security.pki.OracleWallet",
//            "oracle.security.crypto.core.Cipher",
//            "oracle.security.crypto.cert.X509"
//        };
//
//        for (String className : classes) {
//            try {
//                Class<?> clazz = Class.forName(className);
//                System.out.println(
//                    className + " : " +
//                    clazz.getProtectionDomain()
//                         .getCodeSource()
//                         .getLocation()
//                );
//            } catch (Throwable e) {
//                System.out.println(className + " : LOAD FAILED");
//                e.printStackTrace();
//            }
//        }

        String url = "jdbc:oracle:thin:@TESTDB20240805_high?TNS_ADMIN=" + walletDir;
//        String url =
//        	    "jdbc:oracle:thin:@(description="
//        	  + "(retry_count=20)"
//        	  + "(retry_delay=3)"
//        	  + "(address=(protocol=tcps)"
//        	  + "(port=1522)"
//        	  + "(host=adb.ap-seoul-1.oraclecloud.com))"
//        	  + "(connect_data=(service_name="
//        	  + "g59e41c38a93be1_testdb20240805_high.adb.oraclecloud.com))"
//        	  + "(security=(ssl_server_dn_match=yes)))";
        Properties props = new Properties();
        props.setProperty("user", "GESG");
        props.setProperty("password", "Wkrqufdlstk1!"); // 실제 비밀번호로 변경
        props.setProperty("oracle.net.tns_admin", walletDir);
        props.setProperty("oracle.net.wallet_location",
            "(SOURCE=(METHOD=FILE)(METHOD_DATA=(DIRECTORY=" + walletDir + ")))");
        props.setProperty("oracle.net.ssl_server_dn_match", "true");
        props.setProperty("oracle.net.CONNECT_TIMEOUT", "10000");

        System.out.println("=== getConnection 시작 ===");
        
        System.out.println("TNS_ADMIN = "
        	    + System.getProperty("oracle.net.tns_admin"));

        	System.out.println("TNSNAMES = "
        	    + new File(walletDir, "tnsnames.ora").getAbsolutePath());
        	
        try (Connection conn = DriverManager.getConnection(url, props)) {
            System.out.println("연결 성공: " + conn.getMetaData().getDatabaseProductVersion());
        } catch (Throwable t) {
            t.printStackTrace();
        } finally {
            System.out.println("=== 테스트 종료 ===");
        }
    }
}