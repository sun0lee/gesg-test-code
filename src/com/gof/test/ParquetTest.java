package com.gof.test;

import java.time.LocalDateTime;
import java.util.Arrays;

import com.gof.entity.IrDcntSceStoBiz;
import com.gof.entity.IrParamHwRnd;
import com.gof.util.ParquetResultWriter;

public class ParquetTest {

    public static void main(String[] args) throws Exception {
    	

        // Hadoop Windows 경로 설정
//        System.setProperty("hadoop.home.dir", "C:\\hadoop");
//
//        System.out.println("hadoop.home.dir = "
//                + System.getProperty("hadoop.home.dir"));
//
//        System.out.println("winutils exists = "
//                + new java.io.File(
//                        "C:\\hadoop\\bin\\winutils.exe"
//                  ).exists());

        IrDcntSceStoBiz sce1 = IrDcntSceStoBiz.builder()
                .baseYymm("202612")
                .applBizDv("KICS")
                .irModelId("HW1F")
                .irCurveId("1010000")
                .irCurveSceNo(1)
                .sceNo(1)
                .matCd("M0012")
                .spotRate(0.025)
                .fwdRate(0.026)
                .lastModifiedBy("TEST")
                .lastUpdateDate(LocalDateTime.now())
                .build();

        IrDcntSceStoBiz sce2 = IrDcntSceStoBiz.builder()
                .baseYymm("202612")
                .applBizDv("KICS")
                .irModelId("HW1F")
                .irCurveId("1010000")
                .irCurveSceNo(1)
                .sceNo(2)
                .matCd("M0012")
                .spotRate(0.027)
                .fwdRate(0.028)
                .lastModifiedBy("TEST")
                .lastUpdateDate(LocalDateTime.now())
                .build();

        IrParamHwRnd rnd1 = IrParamHwRnd.builder()
                .baseYymm("202612")
                .irModelId("HW1F")
                .irCurveId("1010000")
                .sceNo(1)
                .matCd("M0012")
                .rndNum(0.123456)
                .lastModifiedBy("TEST")
                .lastUpdateDate(LocalDateTime.now())
                .build();

        IrParamHwRnd rnd2 = IrParamHwRnd.builder()
                .baseYymm("202612")
                .irModelId("HW1F")
                .irCurveId("1010000")
                .sceNo(2)
                .matCd("M0012")
                .rndNum(0.654321)
                .lastModifiedBy("TEST")
                .lastUpdateDate(LocalDateTime.now())
                .build();

        try (ParquetResultWriter writer = new ParquetResultWriter(
                "D:/esg-parquet/test/sce-test.parquet",
                "D:/esg-parquet/test/rnd-test.parquet")) {

            writer.writeSce(Arrays.asList(sce1, sce2));
            writer.writeRnd(Arrays.asList(rnd1, rnd2));
        }

        System.out.println("Parquet 파일 생성 완료");
    }
}
