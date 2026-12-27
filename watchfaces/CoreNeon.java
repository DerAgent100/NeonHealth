import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.geom.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

/** Reproduzierbare Theme-Studio-Quelldateien für das HWHD07-Profil. Java 21. */
public class CoreNeon {
    static final Path root=Path.of("watchfaces/build/Revision212/CoreNeon"), res=root.resolve("watchface/res");
    static final Color cyan=new Color(0x10e2f5), red=new Color(0xff4863), white=new Color(0xf4f8ff);
    static final StringBuilder xml=new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<watchface>\n");
    static final BufferedImage preview=new BufferedImage(194,368,BufferedImage.TYPE_INT_RGB);
    static int idx, widget, resource = 2;
    static Graphics2D graphics(BufferedImage img){
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }
    static void text(Graphics2D g,String s,int x,int y,int size,Color c,boolean bold){
        g.setColor(c); g.setFont(new Font("Segoe UI",bold?Font.BOLD:Font.PLAIN,size));
        FontMetrics fm=g.getFontMetrics();
        g.drawString(s,x-fm.stringWidth(s)/2,y+(fm.getAscent()-fm.getDescent())/2);
    }
    static void frame(Graphics2D g,int x,int y,int w,int h,int k){
        int r=x+w,b=y+h;
        var p=new Polygon(new int[]{x+k,r-k,r,r,r-k,x+k,x,x},new int[]{y,y,y+k,b-k,b,b,b-k,y+k},8);
        g.setPaint(new GradientPaint(x,y,new Color(0x061831),r,b,new Color(0x020818)));
        g.fill(p);g.setColor(new Color(0x0b889f));g.draw(p);
        g.setColor(cyan);g.drawLine(x+k,y,x+k+12,y);g.drawLine(r-k-12,b,r-k,b);
    }
    static void backdrop(Graphics2D g){
        g.setColor(new Color(0x010919));g.fillRect(0,0,194,368);
        g.setColor(cyan);
        for(int d:new int[]{1,-1}) g.fillPolygon(new int[]{97,97+d*25,97+d*16,97+d*11,97},new int[]{17,3,13,12,21},5);
        frame(g,10,26,174,50,16);frame(g,5,81,184,68,22);
        frame(g,6,155,87,98,12);frame(g,101,155,87,98,12);
        frame(g,6,258,87,91,13);frame(g,98,254,90,42,8);frame(g,98,299,90,45,9);
        g.setColor(cyan);g.drawLine(107,29,95,73);
        g.fillRect(81,103,5,6);g.fillRect(81,119,5,6);
        for(int i=0;i<10;i++){
            int x=39+i*11;
            g.setColor(i<6?cyan:new Color(0x11506a));
            g.fillPolygon(new int[]{x,x+5,x+14,x+9},new int[]{148,142,142,148},4);
        }
        g.setColor(cyan);
        g.setStroke(new BasicStroke(2.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.fillOval(51,163,6,6);g.drawPolyline(new int[]{40,45,51,57,61},new int[]{173,169,171,177,173},5);
        g.drawPolyline(new int[]{51,46,53,50},new int[]{171,178,182,188},4);
        g.drawPolyline(new int[]{46,41,36},new int[]{178,184,181},3);
        g.drawOval(166,312,12,12);g.fillOval(170,316,5,5);
        g.fillPolygon(new int[]{97,93,101},new int[]{354,360,360},3);
        g.fillPolygon(new int[]{52,44,49,47,55,50},new int[]{286,298,298,306,294,294},6);
        g.setColor(red);g.fillOval(135,167,11,11);g.fillOval(144,167,11,11);
        g.fillPolygon(new int[]{135,155,145},new int[]{174,174,185},3);
        g.setStroke(new BasicStroke(1));g.drawPolyline(new int[]{111,121,128,134,139,145,150,155,164,170,178},
            new int[]{241,239,242,237,240,226,245,236,241,239,240},11);
        g.setColor(new Color(0xff9928));g.fillPolygon(new int[]{112,109,113,115,119,125,124,119},new int[]{285,278,273,277,266,278,284,287},8);
        text(g,"Steps",49,216,11,red,false);text(g,"Bpm",145,216,11,red,false);
        text(g,"Kcal",151,286,10,red,false);text(g,"m",134,333,10,red,false);
        text(g,"-",140,41,15,cyan,false);
    }
    static void start(String label){
        xml.append("  <element label=\""+label+"\""+(label.equals("widget")?"":" is_support_option=\"false\"")+">\n");idx=0;
    }
    static void end(){xml.append("  </element>\n");}
    static void box(int type,String rect){
        xml.append("    <container index=\""+widget+++"\" data_type=\""+type+"\" rect=\""+rect+"\" res_preview=\"\" is_support_option=\"false\">\n");idx=0;
    }
    static void closeBox(){xml.append("    </container>\n");}
    static void layer(String attr){xml.append("      <layer index=\""+idx+++"\" "+attr+"/>\n");}
    // Messwerte als Ziffernfolgen. Firmware-Textfelder zeigten auf dem Band 8 „Neustart“.
    static void number(int type,String sample,int x,int y,int w,int h)throws Exception{
        int size=switch(type){case 4,1->18; case 238->19; default->23;};
        int width=switch(type){case 4,1,238->11; default->14;};
        int height=size+5, cx=x+w/2, top=y+(h-height)/2;
        StringJoiner names=new StringJoiner(",");
        String dash="";
        for(int i=0;i<=10;i++){
            BufferedImage img=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
            var g=graphics(img);
            if(i==10){g.setColor(white);g.fillRect(2,height/2,width-4,2);}
            else text(g,""+i,width/2,height/2,size,white,true);
            g.dispose();
            String file=String.format(Locale.ROOT,"A100_%03d.png",++resource);
            ImageIO.write(img,"png",res.resolve(file).toFile());
            if(i==10) dash=file;
            else names.add(file);
        }
        layer("draw_type=\"combined_res\" res_align=\"center\" value_type=\""+type+
              "\" res_name=\""+names+"\" res_default=\""+dash+","+dash+"\" res_sign=\""+
              (type==4?dash:"")+"\" res_position=\""+cx+","+top+"\"");
        var g=graphics(preview);
        text(g,sample,cx,y+h/2,size,white,true);
        g.dispose();
    }
    static void select(int type,int count,int sample,int x,int y,int w,int h,BiConsumer<Graphics2D,Integer> paint)throws Exception{
        var names=new StringJoiner(",");
        for(int i=0;i<count;i++){
            var img=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            var g=graphics(img);paint.accept(g,i);g.dispose();
            String name=String.format(Locale.ROOT,"A100_%03d.png",++resource);
            // Beim HWT-Import entfernt Theme Studio den ersten Eintrag dieser 1-basierten Felder.
            if(i==0 && (type==51 || type==52)) names.add(name);
            names.add(name);ImageIO.write(img,"png",res.resolve(name).toFile());
            if(i==sample){g=graphics(preview);g.drawImage(img,x,y,null);g.dispose();}
        }
        layer("draw_type=\"selected_res\" value_type=\""+type+"\" res_name=\""+names+"\" res_position=\""+x+","+y+"\"");
    }
    static void digit(int type,int count,int value,int x,int y,int w,int h,int font,Color col)throws Exception{
        select(type,count,value,x,y,w,h,(g,i)->text(g,""+i,w/2,h/2,font,col,true));
    }
    static void weather(Graphics2D g,int n){
        g.setColor(new Color(0xffbc47));
        if(n==0){text(g,"–",14,14,18,white,false);return;}
        if(n==2){g.fillOval(3,3,21,21);g.setComposite(AlphaComposite.Clear);g.fillOval(10,0,18,18);return;}
        if(n==1||n==4){
            for(int i=0;i<8;i++){g.drawLine(14,1,14,4);g.rotate(Math.PI/4,14,14);}
            g.fillOval(6,6,16,16);
        }
        if(n==1)return;
        g.setColor(n==8?new Color(0xc39561):white);g.fillOval(7,7,14,13);g.fillRoundRect(2,13,24,8,7,7);
        g.setColor(cyan);
        if(n==5||n==7)for(int j=6;j<25;j+=7)g.drawLine(j,23,j-2,26);
        if(n==6)g.fillPolygon(new int[]{15,9,14,12,20},new int[]{16,23,23,28,20},5);
        if(n>7)g.drawLine(5,24,23,24);
    }
    static void jpg(String name,int w,int h)throws Exception{
        var img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);var g=graphics(img);
        g.drawImage(preview,0,0,w,h,null);g.dispose();
        ImageIO.write(img,"jpg",root.resolve("preview/"+name+".jpg").toFile());
    }
    static void archive(Path dir,Path output,String prefix)throws Exception{
        try(var zip=new ZipOutputStream(Files.newOutputStream(output));var files=Files.walk(dir)){
            for(Path file:files.filter(Files::isRegularFile).sorted().toList()){
                String path=dir.relativize(file).toString().replace('\\','/');
                if(path.equals("com.huawei.watchface"))continue;
                zip.putNextEntry(new ZipEntry(prefix+path));Files.copy(file,zip);zip.closeEntry();
            }
        }
    }
    public static void main(String[] args)throws Exception{
        Files.createDirectories(res);Files.createDirectories(root.resolve("preview"));
        String metadata="""
            <?xml version="1.0" encoding="UTF-8"?>
            <HwTheme><title>Core Neon</title><title-cn>霓虹核心</title-cn>
            <author>NeonHealth</author><designer>NeonHealth</designer><screen>HWHD07</screen>
            <version>2.1.2</version><font>Default</font><font-cn>默认</font-cn>
            <briefinfo>{"en_US":"Cyan digital dashboard for Band 8","zh_CN":"数字运动表盘"}</briefinfo></HwTheme>
            """;
        Files.writeString(root.resolve("description.xml"),metadata);
        Files.writeString(root.resolve("watchface/watch_face_info.xml"),metadata);
        var g=graphics(preview);backdrop(g);g.dispose();
        ImageIO.write(preview,"bmp",res.resolve("A100_002.bmp").toFile());
        start("background");layer("draw_type=\"single_res\" res_name=\"A100_002.bmp\" res_position=\"0,0\"");end();
        start("widget");
        box(10,"6,155,87,98");number(0,"7645",10,180,79,32);
        select(239,11,8,16,225,68,22,(p,i)->{
            for(int k=0;k<17;k++){p.setColor(k*10<i*17?cyan:new Color(0x134151));int h=5+k*7%16;p.fillRect(k*4,21-h,2,h);}
        });closeBox();
        box(11,"101,155,87,98");number(2,"97",106,180,77,32);closeBox();
        box(12,"98,254,90,42");number(1,"328",124,254,54,32);closeBox();
        box(24,"98,299,90,45");number(238,"3660",102,299,63,32);closeBox();
        box(17,"6,258,87,91");
        select(54,11,8,13,268,73,73,(p,i)->{
            p.setStroke(new BasicStroke(4));p.setColor(new Color(0x123644));p.drawOval(4,4,64,64);
            p.setColor(cyan);p.drawArc(4,4,64,64,90,-36*i);
            p.setColor(new Color(0xffdb29));p.drawArc(4,4,64,64,90,360-36*i);
        });number(9,"80",19,299,61,32);closeBox();
        box(21,"10,26,98,50");select(53,11,4,17,37,28,28,CoreNeon::weather);
        number(4,"24",43,29,40,32);
        select(73,2,0,81,34,20,20,(p,i)->text(p,i==0?"°C":"°F",10,10,13,white,false));closeBox();end();
        start("date");
        select(51,12,9,112,30,25,22,(p,i)->text(p,String.format(Locale.ROOT,"%02d",i+1),12,11,16,cyan,false));
        digit(70,4,1,144,30,11,22,16,cyan);digit(71,10,8,155,30,11,22,16,cyan);
        select(52,7,4,112,51,52,19,(p,i)->text(p,"MO DI MI DO FR SA SO".split(" ")[i],26,9,14,white,false));end();
        start("time");
        digit(59,3,1,24,87,28,50,46,white);digit(60,10,0,51,87,28,50,46,white);
        digit(61,6,0,89,87,28,50,46,white);digit(62,10,8,116,87,28,50,46,white);
        digit(63,6,3,147,108,13,24,20,cyan);digit(64,10,6,160,108,13,24,20,cyan);
        end();xml.append("</watchface>\n");
        Files.writeString(root.resolve("watchface/watch_face_config.xml"),xml);
        jpg("cover",506,960);jpg("icon_small",206,390);
        ImageIO.write(preview,"png",root.resolveSibling("CoreNeon.png").toFile());
        var thumb = new BufferedImage(126,238,BufferedImage.TYPE_INT_RGB);
        var tg = graphics(thumb);
        tg.drawImage(preview,0,0,126,238,null);
        tg.dispose();
        ImageIO.write(thumb,"bmp",res.resolve("A100_001.bmp").toFile());
        archive(root,root.resolveSibling("Core Neon.hwt"),"");
    }
}
