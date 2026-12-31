package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import java.math.*;

final class CalculatorScreen extends DeviceScreen {
    private String display="0", operator="";
    private BigDecimal stored=BigDecimal.ZERO;
    private boolean fresh=true;
    private static final String[][] KEYS={{"AC","±","%","÷"},{"7","8","9","×"},{"4","5","6","−"},{"1","2","3","+"},{"0",".","⌫","="}};
    CalculatorScreen(Screen previous) { super("Calculator",previous); }
    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back",left(),y+14,60,18,this::onClose);
        int bw=(wide()-9)/4, step=Math.max(15,Math.min(35,(h-105)/5));
        for (int r=0;r<5;r++) for (int c=0;c<4;c++) {
            String key=KEYS[r][c];
            button(key,left()+c*(bw+3),y+78+r*step,bw,step-3,()->press(key));
        }
    }
    private void press(String key) {
        if (key.equals("AC")) { display="0"; operator=""; stored=BigDecimal.ZERO; fresh=true; return; }
        if (display.equals("Error")) { display="0"; fresh=true; operator=""; }
        if (key.length()==1 && Character.isDigit(key.charAt(0))) {
            if (fresh || display.equals("0")) { display=key; fresh=false; }
            else if (display.length()<16) display+=key;
        } else if (key.equals(".")) {
            if (fresh) { display="0."; fresh=false; } else if (!display.contains(".")) display+=".";
        } else if (key.equals("⌫")) {
            if (!fresh) display=display.length()<=1?"0":display.substring(0,display.length()-1);
        } else if (key.equals("±") || key.equals("%")) {
            BigDecimal n=new BigDecimal(display);
            display=format(key.equals("±")?n.negate():n.movePointLeft(2)); fresh=false;
        } else {
            BigDecimal n=new BigDecimal(display);
            if (!operator.isEmpty() && !fresh) {
                try {
                    stored=switch(operator) {
                        case "+" -> stored.add(n); case "−" -> stored.subtract(n); case "×" -> stored.multiply(n);
                        case "÷" -> stored.divide(n,MathContext.DECIMAL64); default -> n;
                    };
                    display=format(stored);
                } catch (ArithmeticException e) { display="Error"; operator=""; fresh=true; return; }
            } else if (operator.isEmpty()) stored=n;
            operator=key.equals("=")?"":key; fresh=true;
        }
    }
    private String format(BigDecimal n) {
        String s=n.round(MathContext.DECIMAL64).stripTrailingZeros().toPlainString();
        return s.length()>20?n.round(new MathContext(10)).toString():s;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,"Calculator",y+38,0xffb7bdc9);
        g.text(font,PhoneStyle.fit(font,display,wide()),left(),y+57,0xffffffff,false);
        super.extractRenderState(g,mx,my,dt);
    }
}
