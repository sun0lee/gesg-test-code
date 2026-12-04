
package com.gof.util;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import org.apache.avro.Schema;
import org.apache.avro.SchemaBuilder;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.Path;
import org.apache.parquet.avro.AvroParquetWriter;
import org.apache.parquet.hadoop.ParquetWriter;
import org.apache.parquet.hadoop.metadata.CompressionCodecName;
import org.apache.parquet.io.OutputFile;
import org.apache.parquet.hadoop.util.HadoopOutputFile;

import com.gof.entity.IrDcntSceStoBiz;
import com.gof.entity.IrParamHwRnd;

public class ParquetResultWriter implements Closeable {

    private final ParquetWriter<GenericRecord> sceWriter;
    private final ParquetWriter<GenericRecord> rndWriter;

    private static final Schema SCE_SCHEMA = createSceSchema();
    private static final Schema RND_SCHEMA = createRndSchema();

    public ParquetResultWriter(String sceFilePath, String rndFilePath)
            throws IOException {

        Files.createDirectories(Paths.get(sceFilePath).getParent());
        Files.createDirectories(Paths.get(rndFilePath).getParent());

        Configuration conf = new Configuration();

        OutputFile sceOutput = HadoopOutputFile.fromPath(
                new Path(sceFilePath), conf);

        OutputFile rndOutput = HadoopOutputFile.fromPath(
                new Path(rndFilePath), conf);

        this.sceWriter = AvroParquetWriter
                .<GenericRecord>builder(sceOutput)
                .withSchema(SCE_SCHEMA)
                .withConf(conf)
                .withCompressionCodec(CompressionCodecName.SNAPPY)
                .build();

        this.rndWriter = AvroParquetWriter
                .<GenericRecord>builder(rndOutput)
                .withSchema(RND_SCHEMA)
                .withConf(conf)
                .withCompressionCodec(CompressionCodecName.SNAPPY)
                .build();
    }

    /**
     * Hibernate PhysicalNamingStrategy와 동일한 컬럼명 변환
     */
    private static String columnName(String fieldName) {
        return PhysicalNamingStrategyImpl.addUnderscores(fieldName);
    }

    public void writeSce(List<IrDcntSceStoBiz> data) throws IOException {

        for (IrDcntSceStoBiz entity : data) {

            GenericRecord record = new GenericData.Record(SCE_SCHEMA);

            record.put(columnName("baseYymm"), entity.getBaseYymm());
            record.put(columnName("applBizDv"), entity.getApplBizDv());
            record.put(columnName("irModelId"), entity.getIrModelId());
            record.put(columnName("irCurveId"), entity.getIrCurveId());
            record.put(columnName("irCurveSceNo"), entity.getIrCurveSceNo());
            record.put(columnName("sceNo"), entity.getSceNo());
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
        }
    }

    public void writeRnd(List<IrParamHwRnd> data) throws IOException {

        for (IrParamHwRnd entity : data) {

            GenericRecord record = new GenericData.Record(RND_SCHEMA);

            record.put(columnName("baseYymm"), entity.getBaseYymm());
            record.put(columnName("irModelId"), entity.getIrModelId());
            record.put(columnName("irCurveId"), entity.getIrCurveId());
            record.put(columnName("sceNo"), entity.getSceNo());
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
        }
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

        if (exception != null) {
            throw exception;
        }
    }
}
