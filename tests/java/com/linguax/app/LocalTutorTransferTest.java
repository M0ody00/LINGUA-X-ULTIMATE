package com.linguax.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

// Executed with the actual Android/MediaPipe API jars on the class path; no weights needed.
public final class LocalTutorTransferTest {
    private static final byte[] BYTES = {4, 7, 12};
    private static void checkRejected(long expected) throws IOException {
        try {
            LocalTutor.transferExact(new ByteArrayInputStream(BYTES), new ByteArrayOutputStream(), expected);
            throw new AssertionError("Accepted unexpected size " + expected);
        } catch (IOException passed) { }
    }
    public static void main(String[] args) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        LocalTutor.transferExact(new ByteArrayInputStream(BYTES), output, BYTES.length);
        if (!Arrays.equals(BYTES, output.toByteArray())) throw new AssertionError("Copy differed");
        checkRejected(BYTES.length - 1);
        checkRejected(BYTES.length + 1);
        Thread.currentThread().interrupt();
        checkRejected(BYTES.length);
        Thread.interrupted();
        System.out.println("PASS: bounded model import rejects short, oversized, and interrupted input");
    }
}
