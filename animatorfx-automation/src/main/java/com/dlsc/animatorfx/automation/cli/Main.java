package com.dlsc.animatorfx.automation.cli;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.exit(AnimatorCli.run(args, System.out, System.err));
    }
}
