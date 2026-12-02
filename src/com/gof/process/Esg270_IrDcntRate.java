package com.gof.process;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.gof.dao.IrCurveSpotDao;
import com.gof.dao.IrCurveYtmDao;
import com.gof.dao.IrDcntRateDao;
import com.gof.entity.IrCurveSpot;
import com.gof.entity.IrCurveYtm;
import com.gof.entity.IrDcntRate;
import com.gof.entity.IrDcntRateBu;
import com.gof.entity.IrParamSw;
import com.gof.enums.EBoolean;
import com.gof.enums.EJob;
import com.gof.model.SmithWilsonKics;
import com.gof.model.SmithWilsonKicsBts;
import com.gof.model.entity.SmithWilsonRslt;
import com.gof.util.DateUtil;
import com.gof.util.StringUtil;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class Esg270_IrDcntRate extends Process {	
	
	public static final Esg270_IrDcntRate INSTANCE = new Esg270_IrDcntRate();
	public static final String jobId = INSTANCE.getClass().getSimpleName().toUpperCase().substring(0, ENTITY_LENGTH);	
	
	public static List<IrDcntRate> createIrDcntRate(String bssd, String applBizDv, Map<String, Map<Integer, IrParamSw>> paramSwMap, Integer projectionYear,  Map<String, EBoolean> ytmUseYnMap) {	
		
		List<IrDcntRate> rst = new ArrayList<IrDcntRate>();
		
		for(Map.Entry<String, Map<Integer, IrParamSw>> curveSwMap : paramSwMap.entrySet()) {			
			
			EBoolean ytmUseYn = ytmUseYnMap.get(curveSwMap.getKey());
			Map<String, IrDcntRate> adjRateSce1Map       = new TreeMap<String, IrDcntRate>();
			Map<String, SmithWilsonRslt> baseRateSce1Map = new TreeMap<String, SmithWilsonRslt>();  			//for using SmithWilsonKicsBts not SmithWilsonKics
//			List<IrDcntRate> adjRateSce1List             = new ArrayList<IrDcntRate>();			                //hereafter for KICS SCE_NO 7 and 8(totalShift)
//			double ltfr1 = 0.0;
//			double shift = 0.0;
			
			for(Map.Entry<Integer, IrParamSw> swSce : curveSwMap.getValue().entrySet()) {				
				
				log.info("BIZ: [{}], IR_CURVE_ID: [{}], IR_CURVE_SCE_NO: [{}]", applBizDv, curveSwMap.getKey(), swSce.getKey());
				List<IrCurveSpot> irCurveSpotList = IrDcntRateDao.getIrDcntRateBuToAdjSpotList(bssd, applBizDv, curveSwMap.getKey(), swSce.getKey());
				
				irCurveSpotList.forEach(s-> log.info("IrCurveSpot : {},{},{}", s.toString()));
				
				if(irCurveSpotList.size()==0) {
					log.warn("No IR Dcnt Rate Data [BIZ: {}, IR_CURVE_ID: {}, IR_CURVE_SCE_NO: {}] in [{}] for [{}]", applBizDv, curveSwMap.getKey(), swSce.getKey(), toPhysicalName(IrDcntRateBu.class.getSimpleName()), bssd);
					continue;
				}				
				
				LocalDate baseDate = DateUtil.convertFrom(bssd).with(TemporalAdjusters.lastDayOfMonth());
//				log.info("{}, {}, {}", swSce.getValue().getLtfr(), swSce.getValue().getLtfrCp(), projectionYear);
								
				SmithWilsonKics swKics = new SmithWilsonKics(baseDate, irCurveSpotList, CMPD_MTD_DISC, true, swSce.getValue().getLtfr(), swSce.getValue().getLtfrCp(), projectionYear, 1, 100, DCB_MON_DIF);				
				List<IrDcntRate> adjRateList = swKics.getSmithWilsonResultList().stream().map(s -> s.convert()).collect(Collectors.toList());
				
				Map<String, IrDcntRate> adjRateMap = adjRateList.stream().collect(Collectors.toMap(IrDcntRate::getMatCd, Function.identity(), (k, v) -> k, TreeMap::new));				
				TreeSet<Double> tenorList = adjRateList.stream().map(s -> Double.valueOf(1.0 * Integer.valueOf(s.getMatCd().substring(1)) / MONTH_IN_YEAR)).collect(Collectors.toCollection(TreeSet::new));
				double[] prjTenor = tenorList.stream().mapToDouble(Double::doubleValue).toArray();				
				
				//for Creating Asset Discount Rate
				if(swSce.getKey().equals(1)) {					
					adjRateSce1Map = adjRateList.stream().collect(Collectors.toMap(IrDcntRate::getMatCd, Function.identity(), (k, v) -> k, TreeMap::new));										
					
						if (ytmUseYn == EBoolean.Y) {
							List<IrCurveYtm> ytmList = IrCurveYtmDao.getIrCurveYtm(bssd, curveSwMap.getKey());
							if(ytmList.size()==0) {
								log.warn("No Historical YTM Data exist for [{}, {}] in [{}]", bssd, curveSwMap.getKey(), jobId);
								continue;						
							}				
							
							SmithWilsonKicsBts swBts = SmithWilsonKicsBts.of()
																		 .baseDate(baseDate)					
																		 .ytmCurveHisList(ytmList)
																		 .alphaApplied(swSce.getValue().getSwAlphaYtm())													 
																		 .freq(swSce.getValue().getFreq())
																		 .build();						
							
							baseRateSce1Map = swBts.getSmithWilsonResultList(prjTenor).stream().collect(Collectors.toMap(SmithWilsonRslt::getMatCd, Function.identity()));
						} 
						else {
							// spot rate를 외부에서 받는 경우 ytm을 사용하지 않고 sw방식으로 base scen을 생성함 
							List<IrCurveSpot> irCurveSpotListA = IrCurveSpotDao.getIrCurveSpot(bssd, curveSwMap.getKey());
							IrCurveSpot lastTenor = irCurveSpotListA.get(irCurveSpotListA.size() - 1);
							
							double ltfrA = lastTenor.getSpotRate();
							
							SmithWilsonKics swKicsA = new SmithWilsonKics(baseDate, irCurveSpotListA, CMPD_MTD_DISC, true
															, ltfrA , projectionYear, 1, 100, DCB_MON_DIF, swSce.getValue().getSwAlphaYtm());
							
							baseRateSce1Map= swKicsA.getSmithWilsonResultList().stream().collect(Collectors.toMap(SmithWilsonRslt::getMatCd, Function.identity()));
						}
					
					// Scenario 1 기준 곡선 반영
					for(IrDcntRate rslt : adjRateList) {						
						rslt.setSpotRate(baseRateSce1Map.get(rslt.getMatCd()).getSpotDisc());
						rslt.setFwdRate (baseRateSce1Map.get(rslt.getMatCd()).getFwdDisc());
					}					
								
				// scen#2 이상 
				// 보험 할인율 시나리오의 충격 차이를 자산 할인율에 반영
				} else {					
					TreeMap<String, Double> spotRateMap = new TreeMap<String, Double>();
					TreeMap<String, Double> fwdRateMap  = new TreeMap<String, Double>();
					
					for(IrDcntRate rslt : adjRateList) {						
						String matCd   = rslt.getMatCd();						
						double adjRate = adjRateMap.get(matCd).getAdjSpotRate();
						double adjDiff = baseRateSce1Map.get(matCd).getSpotDisc() - adjRateSce1Map.get(matCd).getAdjSpotRate();
						
						rslt.setSpotRate(adjRate + adjDiff);						
						spotRateMap.put(matCd, adjRate + adjDiff);
					}					
					fwdRateMap = irSpotDiscToFwdM1Map(spotRateMap);					

					for(IrDcntRate rslt : adjRateList) {
						rslt.setFwdRate(fwdRateMap.get(rslt.getMatCd()).doubleValue());
					}					 
				}

				for(IrDcntRate rslt : adjRateList) {
					rslt.setBaseYymm(bssd);
					rslt.setApplBizDv(applBizDv);
					rslt.setIrCurveId(curveSwMap.getKey());
					rslt.setIrCurveSceNo(swSce.getKey());
					rslt.setLastModifiedBy(jobId);
					rslt.setLastUpdateDate(LocalDateTime.now());
				}				
				
				
				for(IrDcntRate dcnt : adjRateList) {
					if(dcnt.getSpotRate().isNaN() 
							|| dcnt.getSpotRate().isInfinite() 
							|| dcnt.getAdjSpotRate().isNaN() 
							|| dcnt.getAdjSpotRate().isInfinite()
							|| dcnt.getFwdRate().isNaN() 
							|| dcnt.getFwdRate().isInfinite()
							|| dcnt.getAdjFwdRate().isNaN() 
							|| dcnt.getAdjFwdRate().isInfinite()
							|| dcnt.getAdjSpotRate()> 1.0 
							|| dcnt.getAdjFwdRate() > 1.0 ) 
					{
//						log.info("{}, {}, {}", curveSwMap.getKey(), swSce.getKey(), dcnt);
						log.error("Smith-Wilson Interpolation is failed. Check Shock Spread Data in [{}] Table for [BIZ: {}, IR_CURVE_ID: {}, IR_CURVE_SCE_NO: {}] in [{}], {}", Process.toPhysicalName(IrCurveYtm.class.getSimpleName()), applBizDv, curveSwMap.getKey(), swSce.getKey(), bssd, dcnt.toString());
						try {
							throw new Exception();
						} catch (Exception e) {
							// TODO Auto-generated catch block
							e.printStackTrace();
						}

					}
					else {
						rst.add(dcnt);
					}
				}
				
			}
		}		
		log.info("{}({}) creates [{}] results of [{}] {}. They are inserted into [{}] Table", jobId, EJob.valueOf(jobId).getJobName(), rst.size(), applBizDv, paramSwMap.keySet(), toPhysicalName(IrDcntRate.class.getSimpleName()));
		
		return rst;		
	}	

}

