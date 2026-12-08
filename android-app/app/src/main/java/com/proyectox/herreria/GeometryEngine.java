package com.proyectox.herreria;
import java.util.ArrayList;
import java.util.List;
public class GeometryEngine{
public static final double MIN_GAP_CM=1.0;
private static double clamp(double v,double a,double b){return Math.max(a,Math.min(b,v));}
private static double[] trimRay(double ox,double oy,double ux,double uy,double maxRay,List<double[]> walls){
double bestT=maxRay;double bestAng=90;
for(double[] w:walls){double wx1=w[0],wy1=w[1],wx2=w[2],wy2=w[3],half=w[4];double wdx=wx2-wx1,wdy=wy2-wy1;double wLen=Math.hypot(wdx,wdy);if(wLen<1e-9)continue;double wux=wdx/wLen,wuy=wdy/wLen;double denom=ux*wdy-uy*wdx;if(Math.abs(denom)<1e-9)continue;double wnx=-wdy/wLen,wny=wdx/wLen;double side=((ox-wx1)*wnx+(oy-wy1)*wny)>=0?1:-1;double ox2=wx1+wnx*half*side,oy2=wy1+wny*half*side;double qpx=ox2-ox,qpy=oy2-oy;double t=(qpx*wdy-qpy*wdx)/denom;double u=(qpx*uy-qpy*ux)/denom;if(t>=0&&t<bestT&&u>=-0.001&&u<=wLen+0.001){bestT=t;double a=Math.toDegrees(Math.acos(clamp(Math.abs(ux*wux+uy*wuy),0,1)));if(a<20)a=20;if(a>90)a=90;bestAng=a;}}return new double[]{bestT,bestAng};}
private static boolean hits(double px,double py,List<double[]> walls,double r){for(double[] w:walls){double dx=w[2]-w[0],dy=w[3]-w[1];double l2=dx*dx+dy*dy;if(l2<1e-9)continue;double t=clamp(((px-w[0])*dx+(py-w[1])*dy)/l2,0,1);double cx=w[0]+dx*t,cy=w[1]+dy*t;if(Math.hypot(px-cx,py-cy)<=r)return true;}return false;}
// Solo paredes PARALELAS al barrote bloquean el vano lateral. Una diagonal que cruza no debe truncar el centro de una vertical.
private static List<double[]> parallelWalls(List<double[]> walls,double ux,double uy){List<double[]> o=new ArrayList<>();for(double[] w:walls){double dx=w[2]-w[0],dy=w[3]-w[1];double l=Math.hypot(dx,dy);if(l<1e-9)continue;double dot=Math.abs((dx/l)*ux+(dy/l)*uy);if(dot>0.866)o.add(w);}return o;}
private static double[] cellSpan(double sx,double sy,double hw,double hh,double nx,double ny,List<double[]> pWalls,double probe){
double sp=nx*sx+ny*sy;double step=0.25;double max=Math.hypot(hw*2,hh*2);double mn=sp,mx=sp;
for(double d=step;d<=max;d+=step){double cp=sp-d;double x=sx+nx*(cp-sp),y=sy+ny*(cp-sp);if(Math.abs(x)>hw||Math.abs(y)>hh)break;if(hits(x,y,pWalls,probe))break;mn=cp;}
for(double d=step;d<=max;d+=step){double cp=sp+d;double x=sx+nx*(cp-sp),y=sy+ny*(cp-sp);if(Math.abs(x)>hw||Math.abs(y)>hh)break;if(hits(x,y,pWalls,probe))break;mx=cp;}
return new double[]{mn,mx};}
// Vano maximo en todo el largo: para triangulo, el vano en la base es mayor que en la punta. Sin esto quedan esquinas vacias foto2.
private static double[] maxSpan(double sx,double sy,double hw,double hh,double ux,double uy,double nx,double ny,List<double[]> pWalls,double probe){
double bestMn=0,bestMx=0,bestLen=-1;double ref=nx*sx+ny*sy;double along0=ux*sx+uy*sy;
for(int s=-40;s<=40;s++){double along=along0+s*2.0;double cx0=nx*ref+ux*along,cy0=ny*ref+uy*along;if(Math.abs(cx0)>hw||Math.abs(cy0)>hh)continue;double mn=ref,mx=ref;for(double d=0.25;d<=Math.hypot(hw*2,hh*2);d+=0.25){double cp=ref-d;double x=nx*cp+ux*along,y=ny*cp+uy*along;if(Math.abs(x)>hw||Math.abs(y)>hh)break;if(hits(x,y,pWalls,probe))break;mn=cp;}for(double d=0.25;d<=Math.hypot(hw*2,hh*2);d+=0.25){double cp=ref+d;double x=nx*cp+ux*along,y=ny*cp+uy*along;if(Math.abs(x)>hw||Math.abs(y)>hh)break;if(hits(x,y,pWalls,probe))break;mx=cp;}double len=mx-mn;if(len>bestLen){bestLen=len;bestMn=mn;bestMx=mx;}}
if(bestLen<0)return cellSpan(sx,sy,hw,hh,nx,ny,pWalls,probe);return new double[]{bestMn,bestMx};}
private static double tip(double half,double ang){if(ang>=89)return 0;return Math.min(half*2,half/Math.tan(Math.toRadians(Math.max(20,ang))));}
public static void calculate(ProjectModel m){
if(m==null)return;double c=2.54;
m.frameFaceCm=m.frameEdgeOn?m.frameSideBIn*c:m.frameSideAIn*c;m.frameDepthCm=m.frameEdgeOn?m.frameSideAIn*c:m.frameSideBIn*c;
m.infillFaceCm=m.infillEdgeOn?m.infillSideBIn*c:m.infillSideAIn*c;m.infillDepthCm=m.infillEdgeOn?m.infillSideAIn*c:m.infillSideBIn*c;
double wOut,hOut;if(m.shape==ProjectModel.ShapeType.RECTANGLE){if(m.isOuterMeasure){wOut=Math.max(10,m.widthCm);hOut=Math.max(10,m.heightCm);}else{wOut=Math.max(10,m.widthCm+2*m.frameFaceCm);hOut=Math.max(10,m.heightCm+2*m.frameFaceCm);}m.innerWidthCm=Math.max(1,wOut-2*m.frameFaceCm);m.innerHeightCm=Math.max(1,hOut-2*m.frameFaceCm);}else{int n=m.shape.sides;double s=m.isOuterMeasure?Math.max(15,m.widthCm):Math.max(15,m.widthCm+2*m.frameFaceCm);m.innerWidthCm=Math.max(2,s-2*m.frameFaceCm);m.innerHeightCm=m.innerWidthCm;wOut=s;hOut=s;}
m.outerSegments.clear();m.innerSegments.clear();m.cutList.clear();
double hwOut=wOut/2,hhOut=hOut/2,hw=m.innerWidthCm/2,hh=m.innerHeightCm/2;
String fa=m.frameMitreCut?"45 deg / 45 deg":"90 deg / 90 deg";
m.outerSegments.add(new ProjectModel.CutPiece("Marco",m.frameProfileName,1,wOut,fa,-hwOut,-hhOut,hwOut,-hhOut));
m.outerSegments.add(new ProjectModel.CutPiece("Marco",m.frameProfileName,1,hOut,fa,hwOut,-hhOut,hwOut,hhOut));
m.outerSegments.add(new ProjectModel.CutPiece("Marco",m.frameProfileName,1,wOut,fa,hwOut,hhOut,-hwOut,hhOut));
m.outerSegments.add(new ProjectModel.CutPiece("Marco",m.frameProfileName,1,hOut,fa,-hwOut,hhOut,-hwOut,-hhOut));
m.innerSegments.add(new ProjectModel.CutPiece("Marco interior",m.frameProfileName,1,m.innerWidthCm,"90 deg / 90 deg",-hw,-hh,hw,-hh));
m.innerSegments.add(new ProjectModel.CutPiece("Marco interior",m.frameProfileName,1,m.innerHeightCm,"90 deg / 90 deg",hw,-hh,hw,hh));
m.innerSegments.add(new ProjectModel.CutPiece("Marco interior",m.frameProfileName,1,m.innerWidthCm,"90 deg / 90 deg",hw,hh,-hw,hh));
m.innerSegments.add(new ProjectModel.CutPiece("Marco interior",m.frameProfileName,1,m.innerHeightCm,"90 deg / 90 deg",-hw,hh,-hw,-hh));
List<double[]> walls=new ArrayList<>();
walls.add(new double[]{-hw,-hh,hw,-hh,0});walls.add(new double[]{hw,-hh,hw,hh,0});walls.add(new double[]{hw,hh,-hw,hh,0});walls.add(new double[]{-hw,hh,-hw,-hh,0});
List<ProjectModel.CutPiece> infill=new ArrayList<>();
double barThick=Math.max(0.5,m.infillFaceCm);double half=barThick/2;
double activeGap=0;int activePlaced=0,activeMax=40;
if(m.infillType==ProjectModel.InfillType.CUSTOM_BRUSH){
for(int si=0;si<m.customStrokes.size();si++){
ProjectModel.CustomStroke st=m.customStrokes.get(si);if(st==null||st.pointsCm.size()<2)continue;
double[] f=st.pointsCm.get(0),l=st.pointsCm.get(st.pointsCm.size()-1);
double sx=clamp((f[0]+l[0])/2,-hw+0.05,hw-0.05),sy=clamp((f[1]+l[1])/2,-hh+0.05,hh-0.05);
double drawn=Math.toDegrees(Math.atan2(l[1]-f[1],l[0]-f[0]));double snapped=Math.round(drawn/45.0)*45.0;double fin=snapped+st.angleOffsetDeg+m.brushTiltAdjustDeg;double rad=Math.toRadians(fin);
double ux=Math.cos(rad),uy=Math.sin(rad),nx=-uy,ny=ux;
List<double[]> pWalls=parallelWalls(walls,ux,uy);double probe=Math.max(0.2,half*0.65);
double[] seedSpan=cellSpan(sx,sy,hw,hh,nx,ny,pWalls,probe);
double[] useSpan=maxSpan(sx,sy,hw,hh,ux,uy,nx,ny,pWalls,probe);
double spanLen=Math.max(0,useSpan[1]-useSpan[0]);
// Max: no cabe otro entero si luz bajaria de 1cm. (span - n*thick)/(n+1) >=1  =>  n <= (span-1)/(thick+1)
int maxBy=Math.max(1,(int)Math.floor((spanLen-MIN_GAP_CM)/(barThick+MIN_GAP_CM)));maxBy=Math.min(40,maxBy);
if(si==m.activeStrokeIndex)activeMax=maxBy;
int wanted=Math.max(1,st.copies);int placed=Math.min(wanted,maxBy);
double gap;double[] spanForPos;
if(placed==1){spanForPos=seedSpan;gap=Math.max(MIN_GAP_CM,(seedSpan[1]-seedSpan[0]-barThick)/2.0);}else{spanForPos=useSpan;gap=Math.max(MIN_GAP_CM,(spanLen-placed*barThick)/(placed+1.0));}
if(si==m.activeStrokeIndex){activeGap=gap;activePlaced=placed;}
double ref=ux*sx+uy*sy;
for(int idx=0;idx<placed;idx++){
if(st.skippedIndices.contains(idx+1)||st.skippedIndices.contains(idx))continue;
double proj=placed==1?(spanForPos[0]+spanForPos[1])/2:spanForPos[0]+gap+half+idx*(barThick+gap);
double cx=nx*proj+ux*ref,cy=ny*proj+uy*ref;
double maxRay=Math.hypot(hw*2,hh*2)*2;
double[] fw=trimRay(cx,cy,ux,uy,maxRay,walls);double[] bw=trimRay(cx,cy,-ux,-uy,maxRay,walls);
double x1=cx-ux*bw[0],y1=cy-uy*bw[0],x2=cx+ux*fw[0],y2=cy+uy*fw[0];
double len=Math.hypot(x2-x1,y2-y1);
double cutLen=Math.max(0,len+tip(half,fw[1])+tip(half,bw[1]));
String ca=String.format("%.0f deg / %.0f deg",bw[1],fw[1]);
ProjectModel.CutPiece p=new ProjectModel.CutPiece("Grupo #"+(si+1),m.infillProfileName,1,cutLen,ca,x1,y1,x2,y2);
p.sourceStrokeIndex=si;p.generatedMemberIndex=idx;p.cutAngleADeg=bw[1];p.cutAngleBDeg=fw[1];infill.add(p);
walls.add(new double[]{x1,y1,x2,y2,half});
}
}
}else if(m.infillType!=ProjectModel.InfillType.NONE){
double ang=0;if(m.infillType==ProjectModel.InfillType.VERTICAL)ang=90;else if(m.infillType==ProjectModel.InfillType.DIAGONAL)ang=45;else if(m.infillType==ProjectModel.InfillType.CROSS_HV)ang=90;else if(m.infillType==ProjectModel.InfillType.CROSS_X)ang=45;
double rad=Math.toRadians(ang),ux=Math.cos(rad),uy=Math.sin(rad),nx=-uy,ny=ux;
List<double[]> pWalls=parallelWalls(walls,ux,uy);double[] span=maxSpan(0,0,hw,hh,ux,uy,nx,ny,pWalls,Math.max(0.2,half*0.65));double spanLen=Math.max(0,span[1]-span[0]);
int maxBy=Math.max(1,(int)Math.floor((spanLen-MIN_GAP_CM)/(barThick+MIN_GAP_CM)));activeMax=maxBy;
int placed=Math.min(Math.max(1,m.infillCount),maxBy);double gap=Math.max(MIN_GAP_CM,(spanLen-placed*barThick)/(placed+1.0));activeGap=gap;activePlaced=placed;
for(int idx=0;idx<placed;idx++){double proj=placed==1?(span[0]+span[1])/2:span[0]+gap+half+idx*(barThick+gap);double cx=nx*proj,cy=ny*proj;double maxRay=Math.hypot(hw*2,hh*2)*2;double[] fw=trimRay(cx,cy,ux,uy,maxRay,walls);double[] bw=trimRay(cx,cy,-ux,-uy,maxRay,walls);double x1=cx-ux*bw[0],y1=cy-uy*bw[0],x2=cx+ux*fw[0],y2=cy+uy*fw[0];double len=Math.hypot(x2-x1,y2-y1);double cutLen=Math.max(0,len+tip(half,fw[1])+tip(half,bw[1]));ProjectModel.CutPiece p=new ProjectModel.CutPiece("Interior",m.infillProfileName,1,cutLen,String.format("%.0f deg / %.0f deg",bw[1],fw[1]),x1,y1,x2,y2);p.cutAngleADeg=bw[1];p.cutAngleBDeg=fw[1];infill.add(p);}
}
m.maxAllowedCopiesForActiveStroke=activeMax;m.clearSpacingCm=Math.max(0,activeGap);m.centerToCenterSpacingCm=m.clearSpacingCm+barThick;
if(m.infillType==ProjectModel.InfillType.CUSTOM_BRUSH&&m.activeStrokeIndex>=0&&m.activeStrokeIndex<m.customStrokes.size())m.spacingAdvisory="Grupo #"+(m.activeStrokeIndex+1)+": "+activePlaced+" pz | Luz libre uniforme: "+String.format("%.1f cm",m.clearSpacingCm);
else if(!infill.isEmpty())m.spacingAdvisory="Relleno: "+activePlaced+" pz | Luz libre uniforme: "+String.format("%.1f cm",m.clearSpacingCm);
else m.spacingAdvisory="Sin relleno";
m.cornerAngleSummary=String.format("Esquina marco: %.0f deg | Corte relleno: ver lista",m.frameMitreCut?45.0:90.0);
m.innerSegments.addAll(infill);m.cutList.addAll(m.outerSegments);m.cutList.addAll(infill);
m.frameStockResult=buildStock("Marco",m.frameProfileName,m.outerSegments,m.frameStockLenM*100,m.frameStockPrice);
m.infillStockResult=buildStock("Relleno",m.infillProfileName,infill,m.infillStockLenM*100,m.infillStockPrice);
m.totalExtrasCost=m.consumablesCost+m.laborCost+m.paintCost;m.totalPurchaseCost=(m.frameStockResult!=null?m.frameStockResult.purchaseCost:0)+(m.infillStockResult!=null?m.infillStockResult.purchaseCost:0);m.totalProjectQuote=m.totalPurchaseCost+m.totalExtrasCost;
}
private static ProjectModel.StockResult buildStock(String role,String prof,List<ProjectModel.CutPiece> pcs,double len,double price){ProjectModel.StockResult r=new ProjectModel.StockResult();r.roleTitle=role;r.profileDesc=prof;r.stockLengthCm=len;double tot=0;for(ProjectModel.CutPiece p:pcs)tot+=p.lengthCm*p.quantity;r.totalUsedNetCm=tot;int bars=len>0?(int)Math.ceil(tot/len):0;r.stockBarsNeeded=bars;r.usableScrapCm=Math.max(0,bars*len-tot);r.wasteScrapCm=0;r.purchaseCost=bars*price;r.netMaterialCost=r.purchaseCost;r.barLayouts.add(role+": "+bars+" barras de "+String.format("%.0f cm",len));return r;}
}
