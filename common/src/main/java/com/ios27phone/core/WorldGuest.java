package com.ios27phone.core;

/** Standalone guest bridge. The guest can use unmodified Minecraft Java. */
public final class WorldGuest {
    public static void main(String[] args) throws Exception {
        if (args.length<1 || args.length>3 || !args[0].matches("[a-f0-9]{32}")) {
            System.out.println("Usage: java -jar phone-world-guest.jar <32-character-invite> [relay-wss-url] [local-port]");
            return;
        }
        String relay=args.length>1?args[1]:"wss://fabric-phone-relay.onrender.com";
        int port=args.length>2?Integer.parseInt(args[2]):25565;
        WorldLocalProxy proxy=new WorldLocalProxy(relay,args[0],port,System.err::println);
        Runtime.getRuntime().addShutdownHook(new Thread(proxy::close));
        System.out.println("In Minecraft Java, use Direct Connection: 127.0.0.1:"+proxy.port());
        System.out.println("Keep this window open while playing. Press Enter to close.");
        System.in.read(); proxy.close();
    }
}
