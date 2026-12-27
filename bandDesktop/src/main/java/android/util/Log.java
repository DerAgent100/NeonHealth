package android.util;

public final class Log { public static void d(String a,String b){} public static void i(String a,String b){} public static void w(String a,String b,Throwable t){ System.err.println(a+": "+b); } }
