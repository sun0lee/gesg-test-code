package com.gof.util;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.List;

import org.apache.avro.Schema;
import org.apache.avro.SchemaBuilder;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.apache.parquet.avro.AvroParquetWriter;
import org.apache.parquet.hadoop.ParquetFileWriter;
import org.apache.parquet.hadoop.ParquetWriter;
import org.apache.parquet.hadoop.metadata.CompressionCodecName;
import org.apache.parquet.io.OutputFile;
import org.apache.parquet.io.PositionOutputStream;

import com.gof.entity.IrDcntSceStoBiz;
import com.gof.entity.IrParamHwRnd;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ParquetResultWriter implements Closeable {

    private final String sceFilePath;
    private final String rndFilePath;

    private final ParquetWriter<GenericRecord> sceWriter;
    private final ParquetWriter<GenericRecord> rndWriter;

    private long sceTotalCount = 0L;
    private long rndTotalCount = 0L;

    private static final Schema SCE_SCHEMA = createSceSchema();
    private static final Schema RND_SCHEMA = createRndSchema();

    /**
     * 기준년월(bssd)과 모델ID(irModelId) 기반으로 표준 파일 경로를 생성하는 팩토리 메서드
     * 예: {baseDir}/{bssd}/E_IR_DCNT_SCE_STO_BIZ_{bssd}_{irModelId}.parquet
     */
    public static ParquetResultWriter forHw1f(String baseDir, String bssd, String irModelId) throws IOException {
        java.nio.file.Path dirPath = Paths.get(baseDir, bssd);
        String scePath = dirPath.resolve(String.format("E_IR_DCNT_SCE_STO_BIZ_%s_%s.parquet", bssd, irModelId)).toString();
        String rndPath = dirPath.resolve(String.format("E_IR_PARAM_HW_RND_%s_%s.parquet", bssd, irModelId)).toString();
        return new ParquetResultWriter(scePath, rndPath);
    }

    public ParquetResultWriter(String sceFilePath, String rndFilePath) throws IOException {
        this.sceFilePath = sceFilePath;
        this.rndFilePath = rndFilePath;

        createParentDirectory(sceFilePath);
        createParentDirectory(rndFilePath);

        // Hadoop FileSystem(winutils.exe) 의존성 없이 순수 Java NIO로 로컬 파일 출력
        OutputFile sceOutput = new LocalNioOutputFile(Paths.get(sceFilePath).toAbsolutePath());
        OutputFile rndOutput = new LocalNioOutputFile(Paths.get(rndFilePath).toAbsolutePath());

        // 재실행 시 기존 파일이 있으면 덮어쓰도록 OVERWRITE 모드 설정 (기존 DB delete 역할)
        this.sceWriter = AvroParquetWriter
                .<GenericRecord>builder(sceOutput)
                .withSchema(SCE_SCHEMA)
                .withWriteMode(ParquetFileWriter.Mode.OVERWRITE)
                .withCompressionCodec(CompressionCodecName.SNAPPY)
                .build();

        this.rndWriter = AvroParquetWriter
                .<GenericRecord>builder(rndOutput)
                .withSchema(RND_SCHEMA)
                .withWriteMode(ParquetFileWriter.Mode.OVERWRITE)
                .withCompressionCodec(CompressionCodecName.SNAPPY)
                .build();

        log.info("ParquetResultWriter initialized. SCE: [{}], RND: [{}]", this.sceFilePath, this.rndFilePath);
    }

    private static void createParentDirectory(String filePath) throws IOException {
        java.nio.file.Path parent = Paths.get(filePath).toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    /**
     * Hibernate PhysicalNamingStrategy와 동일한 컬럼명 변환
     */
    private static String columnName(String fieldName) {
        return PhysicalNamingStrategyImpl.addUnderscores(fieldName);
    }

    /**
     * 엔티티 필드가 String 또는 Number(Integer 등)일 경우 모두 안전하게 Integer로 변환
     */
    private static Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Integer) {
            return (Integer) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return Integer.valueOf(value.toString().trim());
    }

    public void writeSce(List<IrDcntSceStoBiz> data) throws IOException {
        if (data == null || data.isEmpty()) {
            return;
        }

        for (IrDcntSceStoBiz entity : data) {
            GenericRecord record = new GenericData.Record(SCE_SCHEMA);

            record.put(columnName("baseYymm"), entity.getBaseYymm());
            record.put(columnName("applBizDv"), entity.getApplBizDv());
            record.put(columnName("irModelId"), entity.getIrModelId());
            record.put(columnName("irCurveId"), entity.getIrCurveId());
            record.put(columnName("irCurveSceNo"), toInteger(entity.getIrCurveSceNo()));
            record.put(columnName("sceNo"), toInteger(entity.getSceNo()));
            record.put(columnName("matCd"), entity.getMatCd());
            record.put(columnName("spotRate"), entity.getSpotRate());
            record.put(columnName("fwdRate"), entity.getFwdRate());
            record.put(columnName("lastModifiedBy"), entity.getLastModifiedBy());
            record.put(
                    columnName("lastUpdateDate"),
                    entity.getLastUpdateDate() == null
                            ? null
                            : entity.getLastUpdateDate().toString()
            );

            sceWriter.write(record);
            sceTotalCount++;
        }
    }

    public void writeRnd(List<IrParamHwRnd> data) throws IOException {
        if (data == null || data.isEmpty()) {
            return;
        }

        for (IrParamHwRnd entity : data) {
            GenericRecord record = new GenericData.Record(RND_SCHEMA);

            record.put(columnName("baseYymm"), entity.getBaseYymm());
            record.put(columnName("irModelId"), entity.getIrModelId());
            record.put(columnName("irCurveId"), entity.getIrCurveId());
            record.put(columnName("sceNo"), toInteger(entity.getSceNo()));
            record.put(columnName("matCd"), entity.getMatCd());
            record.put(columnName("rndNum"), entity.getRndNum());
            record.put(columnName("lastModifiedBy"), entity.getLastModifiedBy());
            record.put(
                    columnName("lastUpdateDate"),
                    entity.getLastUpdateDate() == null
                            ? null
                            : entity.getLastUpdateDate().toString()
            );

            rndWriter.write(record);
            rndTotalCount++;
        }
    }

    public long getSceTotalCount() {
        return sceTotalCount;
    }

    public long getRndTotalCount() {
        return rndTotalCount;
    }

    private static Schema createSceSchema() {
        return SchemaBuilder.record("IrDcntSceStoBiz")
                .namespace("com.gof.parquet")
                .fields()
                .name(columnName("baseYymm"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("applBizDv"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("irModelId"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("irCurveId"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("irCurveSceNo"))
                    .type().nullable().intType().noDefault()
                .name(columnName("sceNo"))
                    .type().nullable().intType().noDefault()
                .name(columnName("matCd"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("spotRate"))
                    .type().nullable().doubleType().noDefault()
                .name(columnName("fwdRate"))
                    .type().nullable().doubleType().noDefault()
                .name(columnName("lastModifiedBy"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("lastUpdateDate"))
                    .type().nullable().stringType().noDefault()
                .endRecord();
    }

    private static Schema createRndSchema() {
        return SchemaBuilder.record("IrParamHwRnd")
                .namespace("com.gof.parquet")
                .fields()
                .name(columnName("baseYymm"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("irModelId"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("irCurveId"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("sceNo"))
                    .type().nullable().intType().noDefault()
                .name(columnName("matCd"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("rndNum"))
                    .type().nullable().doubleType().noDefault()
                .name(columnName("lastModifiedBy"))
                    .type().nullable().stringType().noDefault()
                .name(columnName("lastUpdateDate"))
                    .type().nullable().stringType().noDefault()
                .endRecord();
    }

    @Override
    public void close() throws IOException {
        IOException exception = null;

        try {
            sceWriter.close();
        } catch (IOException e) {
            exception = e;
        }

        try {
            rndWriter.close();
        } catch (IOException e) {
            if (exception == null) {
                exception = e;
            } else {
                exception.addSuppressed(e);
            }
        }

        log.info("ParquetResultWriter closed. Total written -> SCE: [{}] ({}), RND: [{}] ({})",
                sceTotalCount, sceFilePath, rndTotalCount, rndFilePath);

        if (exception != null) {
            throw exception;
        }
    }

    /**
     * Windows(winutils.exe) 및 Hadoop FileSystem 의존성을 제거하기 위한 순수 Java NIO 기반 OutputFile 구현체
     */
    private static class LocalNioOutputFile implements OutputFile {

        private static final int BUFFER_SIZE = 64 * 1024;
        private final java.nio.file.Path path;

        private LocalNioOutputFile(java.nio.file.Path path) {
            this.path = path;
        }

        @Override
        public PositionOutputStream create(long blockSizeHint) throws IOException {
            OutputStream out = Files.newOutputStream(
                    path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return new LocalPositionOutputStream(new BufferedOutputStream(out, BUFFER_SIZE));
        }

        @Override
        public PositionOutputStream createOrOverwrite(long blockSizeHint) throws IOException {
            OutputStream out = Files.newOutputStream(
                    path, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            return new LocalPositionOutputStream(new BufferedOutputStream(out, BUFFER_SIZE));
        }

        @Override
        public boolean supportsBlockSize() {
            return false;
        }

        @Override
        public long defaultBlockSize() {
            return 0;
        }

        public String getPath() {
            return path.toString();
        }
    }

    private static class LocalPositionOutputStream extends PositionOutputStream {

        private final OutputStream out;
        private long pos = 0L;

        private LocalPositionOutputStream(OutputStream out) {
            this.out = out;
        }

        @Override
        public long getPos() {
            return pos;
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            pos++;
        }

        @Override
        public void write(byte[] b) throws IOException {
            out.write(b);
            pos += b.length;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            pos += len;
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() throws IOException {
            out.close();
        }
    }
}