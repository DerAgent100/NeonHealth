package android.util;

public record Pair<A,B>(A first,B second) { public static <A,B> Pair<A,B> create(A a,B b){return new Pair<>(a,b);} }
