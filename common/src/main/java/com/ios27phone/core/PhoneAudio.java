package com.ios27phone.core;

import javax.sound.sampled.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

public final class PhoneAudio {
    public static final int RATE = 48000, FRAME_BYTES = 1920;
    private static final int[] RATES = {48000, 44100, 32000, 16000};
    private final ExecutorService workers = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ios27phone-audio"); t.setDaemon(true); return t;
    });
    private static final class Stream {
        final ArrayBlockingQueue<byte[]> frames = new ArrayBlockingQueue<>(5);
        volatile long last = System.nanoTime();
        boolean started;
        int gaps;
    }
    private final ConcurrentHashMap<String,Stream> streams = new ConcurrentHashMap<>();
    private volatile int generation;
    private volatile TargetDataLine mic;
    private volatile SourceDataLine speaker;
    private static AudioFormat format(int rate) { return new AudioFormat(rate,16,1,true,false); }

    public static List<String> devices(boolean input) {
        List<String> names = new ArrayList<>(List.of("System default"));
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            try {
                Mixer mixer = AudioSystem.getMixer(info);
                for (int rate : RATES) if (mixer.isLineSupported(new DataLine.Info(
                        input ? TargetDataLine.class : SourceDataLine.class, format(rate)))) {
                    if (!names.contains(info.getName())) names.add(info.getName());
                    break;
                }
            } catch (RuntimeException ignored) {}
        }
        return names;
    }
    private static DataLine openLine(boolean input, String name) throws LineUnavailableException {
        Mixer selected = null;
        if (name != null && !name.isBlank() && !name.equals("System default")) {
            for (Mixer.Info info : AudioSystem.getMixerInfo())
                if (info.getName().equals(name)) { selected = AudioSystem.getMixer(info); break; }
            if (selected == null) throw new LineUnavailableException("Device unavailable: " + name);
        }
        Exception failure = null;
        for (int rate : RATES) {
            DataLine line = null;
            try {
                AudioFormat fmt = format(rate);
                DataLine.Info info = new DataLine.Info(input ? TargetDataLine.class : SourceDataLine.class, fmt);
                line = (DataLine)(selected == null ? AudioSystem.getLine(info) : selected.getLine(info));
                int buffer = (rate/50)*2*6;
                if (input) ((TargetDataLine)line).open(fmt,buffer);
                else ((SourceDataLine)line).open(fmt,buffer);
                line.start(); return line;
            } catch (Exception e) { failure = e; if (line != null) line.close(); }
        }
        throw new LineUnavailableException("Cannot open audio device: " + failure);
    }
    public synchronized void stop() {
        generation++;
        if (mic != null) { mic.stop(); mic.close(); mic = null; }
        if (speaker != null) { speaker.stop(); speaker.close(); speaker = null; }
        streams.clear();
    }
    private record Lines(TargetDataLine in, SourceDataLine out) {}
    private synchronized Lines open(String input, String output, int expected) throws LineUnavailableException {
        if (generation != expected) return null;
        try {
            mic = (TargetDataLine)openLine(true,input);
            speaker = (SourceDataLine)openLine(false,output);
            return new Lines(mic,speaker);
        } catch (LineUnavailableException | RuntimeException e) { stop(); throw e; }
    }
    private static int sample(byte[] data, int i) { return (short)((data[2*i]&255) | (data[2*i+1]<<8)); }
    private static void put(byte[] data, int i, int s) {
        s = Math.max(-32768,Math.min(32767,s)); data[2*i]=(byte)s; data[2*i+1]=(byte)(s>>8);
    }
    public static byte[] resample(byte[] data, int samples) {
        int n = data.length/2;
        if (n == samples) return data;
        byte[] result = new byte[samples*2];
        if (n == 0) return result;
        for (int i=0;i<samples;i++) {
            double pos = (double)i*n/samples;
            int a = Math.min(n-1,(int)pos), b = Math.min(n-1,a+1);
            put(result,i,(int)(sample(data,a)+(sample(data,b)-sample(data,a))*(pos-a)));
        }
        return result;
    }
    private static byte[] readFrame(TargetDataLine line) {
        byte[] frame = new byte[((int)line.getFormat().getSampleRate()/50)*2];
        int offset=0;
        while (offset < frame.length && line.isOpen()) {
            int n = line.read(frame,offset,frame.length-offset);
            if (n <= 0) return null;
            offset += n;
        }
        return offset == frame.length ? resample(frame,960) : null;
    }
    public synchronized void start(String input, String output, Consumer<byte[]> transmit, Consumer<String> error) {
        stop(); int expected = generation;
        workers.execute(() -> {
            try {
                Lines lines = open(input,output,expected);
                if (lines == null) return;
                workers.execute(() -> {
                    try {
                        while (generation == expected) {
                            byte[] frame = readFrame(lines.in());
                            if (frame != null && generation == expected) transmit.accept(frame);
                        }
                    } catch (RuntimeException ignored) {}
                });
                int samples = (int)lines.out().getFormat().getSampleRate()/50;
                long next = System.nanoTime();
                while (generation == expected) {
                    int[] sum = new int[960]; int count=0;
                    long now=System.nanoTime();
                    for (var entry : streams.entrySet()) {
                        Stream stream=entry.getValue();
                        if (!stream.started && stream.frames.size()>=2) stream.started=true;
                        byte[] frame=stream.started?stream.frames.poll():null;
                        if (frame != null) {
                            stream.gaps=0;
                            count++;
                            for (int i=0;i<960;i++) sum[i]+=sample(frame,i);
                        } else {
                            if (stream.started && ++stream.gaps>=3) stream.started=false;
                            if (now-stream.last > 2_000_000_000L) streams.remove(entry.getKey(),stream);
                        }
                    }
                    if (count > 0) {
                        byte[] mixed=new byte[FRAME_BYTES];
                        int peak=1;
                        for (int value:sum) peak=Math.max(peak,Math.abs(value));
                        double gain=Math.min(1,32000.0/peak);
                        for (int i=0;i<960;i++) put(mixed,i,(int)(sum[i]*gain));
                        byte[] out=resample(mixed,samples);
                        lines.out().write(out,0,out.length);
                    }
                    next += 20_000_000L;
                    if (next < System.nanoTime()-40_000_000L) next=System.nanoTime();
                    LockSupport.parkNanos(Math.max(0,next-System.nanoTime()));
                }
            } catch (Exception e) {
                synchronized (this) { if (generation == expected) stop(); }
                error.accept("Audio unavailable: " + e.getMessage());
            }
        });
    }
    public void receive(String sender, byte[] frame) {
        if (frame.length == 640) frame=resample(frame,960);
        if (frame.length != FRAME_BYTES || speaker == null || sender == null) return;
        Stream stream=streams.computeIfAbsent(sender,k -> new Stream());
        stream.last=System.nanoTime();
        if (!stream.frames.offer(frame)) { stream.frames.poll(); stream.frames.offer(frame); }
    }
    public synchronized void test(String input, String output, Consumer<String> status) {
        stop(); int expected=generation;
        workers.execute(() -> {
            try {
                Lines lines=open(input,output,expected);
                if (lines == null) return;
                status.accept("Testing for 3 seconds");
                int samples=(int)lines.out().getFormat().getSampleRate()/50;
                for (int i=0;i<150 && generation==expected;i++) {
                    byte[] frame=readFrame(lines.in());
                    if (frame != null && generation==expected) {
                        byte[] out=resample(frame,samples); lines.out().write(out,0,out.length);
                    }
                }
                synchronized (this) { if (generation==expected) stop(); }
                status.accept("Audio test finished");
            } catch (Exception e) {
                synchronized (this) { if (generation==expected) stop(); }
                status.accept("Audio test failed: " + e.getMessage());
            }
        });
    }
    public void tone(String output, boolean ring) {
        workers.execute(() -> {
            SourceDataLine out=null;
            try {
                out=(SourceDataLine)openLine(false,output);
                int rate=(int)out.getFormat().getSampleRate(), samples=ring ? rate*3/5 : rate/5;
                byte[] data=new byte[samples*2];
                for (int i=0;i<samples;i++) {
                    double t=(double)i/rate, env=Math.min(1,Math.min(t*100,(samples-i)*100.0/rate));
                    double hz=ring ? (t<.3 ? 660 : 880) : (t<.1 ? 880 : 1174.66);
                    put(data,i,(int)(3500*env*Math.sin(2*Math.PI*hz*t)));
                }
                out.write(data,0,data.length); out.drain();
            } catch (Exception ignored) {} finally { if (out != null) out.close(); }
        });
    }
}
