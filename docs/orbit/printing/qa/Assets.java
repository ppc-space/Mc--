import java.nio.file.*;
import java.util.zip.GZIPInputStream;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
class Assets {
    public static void main(String[] args)throws Exception{
        Path path=Path.of("../../../src/main/resources/assets/void_aperture");
        if(ImageIO.read(path.resolve("textures/block/orbit_print_white.png").toFile()).getRGB(0,0)!=0xffffffff)throw new AssertionError();
        try(DataInputStream s=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(path.resolve("orbitprint/b.mesh.gz")))))){
            if(s.readInt()!=0x4f524231||s.readInt()!=13)throw new AssertionError();
            int total=0;
            for(int i=0;i<13;i++){
                int n=s.readInt();
                if(n<=0||n>20000)throw new AssertionError();
                total+=n;
                double[] min={99,99,99},max={-99,-99,-99};
                for(int f=0;f<n;f++){
                    s.readInt();
                    for(int v=0;v<4;v++)for(int d=0;d<3;d++){
                        double x=s.readShort()/768d;
                        min[d]=Math.min(min[d],x);max[d]=Math.max(max[d],x);
                        if(Math.abs(x)>33)throw new AssertionError();
                    }
                }
                if(i==0&&(min[1]>0||max[1]<32||max[2]<14||min[0]>-14))throw new AssertionError();
                if(i>=10&&i<=11&&(min[1]<-1||max[1]>1))throw new AssertionError();
                System.out.println("Group "+i+" / "+n+" quads   "+Arrays.toString(min)+" .. "+Arrays.toString(max));
            }
            if(s.read()!=-1)throw new AssertionError();
            System.out.println("PASS texture, 13 mesh groups, "+total+" faces");
        }
    }
}
