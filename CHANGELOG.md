Next
====
### :boom: Breaking changes
The formats `dev.mauch.spark.excel` (V1) and `excel` (V2) now use the same implementation.
V1 still writes a single file and can append to it. All other V1 behavior is now that of V2.

For `dev.mauch.spark.excel`:
- Schema inference finds Integer, Long and Decimal, not only Double, and also looks into text cells. It uses all rows, unless `excerptSize` is set.
- The options `addColorColumns`, `treatEmptyValuesAsNulls` and `setErrorCellsToFallbackValues` are removed and ignored. Empty text is null, unless `nullValue` is set.
- Error cells are read as their text (e.g. `#N/A`) into String columns. An error in a formula is `NaN` in Double columns. Set `useNullForErrorCells` to get null.
- Completely empty rows are skipped, unless `keepUndefinedRows` is set.
- A cell that cannot be converted becomes null. Before, its whole row was dropped silently. See the `mode` option.
- A sheet name that consists of digits is first used as a name, then as an index.
- Paths follow Spark's file source rules: directories and glob patterns work, but files whose name starts with `_` or `.` are skipped, and `[`, `]`, `{`, `}`, `*`, `?` must be escaped.
- A schema is applied by position, starting at the first column of `dataAddress`. Before, columns without a header cell were skipped.
- Text timestamps are parsed in `spark.sql.session.timeZone` (or the `timeZone` option), not in the time zone of the JVM.
- `overwrite` of a path that is a directory fails. Before, the directory was deleted.
- Default formats for written dates and timestamps are `yyyy-MM-dd` and `yyyy-MM-dd HH:mm:ss`.
- `spark.read.excel(...)` and `df.write.excel(...)` lose the parameters of removed options, and `preHeader` and `workbookPassword` on write, which had no effect.

For `excel`:
- Writing respects the end of a `dataAddress` range. Rows and columns outside of it are dropped, as documented.
- Files that cannot be read (missing file, unknown sheet or table, wrong password, corrupt file, table with `maxRowsInMemory`) fail. Before, they returned no rows with Spark 3.4.2+. To skip corrupt files, give a schema and set `ignoreCorruptFiles` (needs Spark 3.4.2+).
- A header that does not match the schema fails if `enforceSchema` is `false`. Before, it returned no rows with Spark 3.4.2+.
- Reading without a path fails. Before, it returned no rows.
- A file that has only a header row has columns. Before, its schema was empty.
- Decimal numbers are written with the format `General`, not `0.00E+000`. `usePlainNumberFormat` has no effect on write.
- Numbers without a date format are read into Date and Timestamp columns as Excel dates. Before, they were read as days or microseconds since 1970.

For both:
- The implicit classes `RichRow`, `RichCell` and `RichSpoiwoSheet` are removed, and spoiwo is no longer a dependency.

### :sparkles: New Features
- `excel`: read tables created with `CREATE TABLE ... USING excel`
- `excel`: write into a named table (`MyTable[#All]`)
- `dev.mauch.spark.excel`: append to xls files, and use `fileExtension` and `maxRowsInMemory` on write

### :bug: Bug Fixes
- `excel`: text cells are read into Date and Timestamp columns, using `dateFormat` and `timestampFormat`. Before, they were always null.
- `excel`: formula cells with a text result are read into Decimal columns, and formula errors are null there, as in Integer columns.
- Formula cells with a date format are read like other date cells: as Timestamp with `inferSchema`, and as the displayed date into String columns. Before, they were numbers such as `45292.0`.
- `excel`: timestamps from 1900 to 1969 with fractions of a second can be written
- `excel`: `enforceSchema=false` works when only some of the columns are selected
- `dev.mauch.spark.excel`: the existing file is kept if the computation of the new rows fails
- `dev.mauch.spark.excel`: data that does not fit on the sheet fails. Before, it was dropped silently.


## [v0.32.0] - 2025-08-01
### :recycle: Refactors
- [`05ba495`](https://github.com/nightscape/spark-excel/commit/05ba4957c7b0e559da5fe84fc9c55580d682bc82) - Use ifdef instead of different source folders *(commit by [@nightscape](https://github.com/nightscape))*

### :wrench: Chores
- [`f01c84c`](https://github.com/nightscape/spark-excel/commit/f01c84ced99e20f2ae7ce8446498321ec703e727) - Update excel-streaming-reader from 5.1.0 to 5.1.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`5879f5d`](https://github.com/nightscape/spark-excel/commit/5879f5dd4e0e0a48d1ffece6f11f46e1cdd426b4) - Update commons-io from 2.19.0 to 2.20.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`165cb02`](https://github.com/nightscape/spark-excel/commit/165cb02fe2a0ac9b07ed3de55c7d180156c813f6) - Update commons-codec from 1.18.0 to 1.19.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`09b2606`](https://github.com/nightscape/spark-excel/commit/09b26069b788e6f41ae3f2bcef06228034699385) - Remove Spark 2.4 *(commit by [@nightscape](https://github.com/nightscape))*


## [v0.31.0] - 2025-07-04
### :wrench: Chores
- [`c091cb1`](https://github.com/nightscape/spark-excel/commit/c091cb1155594518bed336660bdb57396155277a) - Update excel-streaming-reader from 5.0.4 to 5.1.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`9b4022a`](https://github.com/nightscape/spark-excel/commit/9b4022afcb48285c6eb92f02a275f7edc38b59e1) - Update scalafmt-core from 3.9.6 to 3.9.7 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`a7a2757`](https://github.com/nightscape/spark-excel/commit/a7a275798468f5ab51f6ab056dce2c2dc8ffbffa) - Update spark-core, spark-hive, spark-sql from 3.5.5 to 3.5.6 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`6580f2e`](https://github.com/nightscape/spark-excel/commit/6580f2e8beb236d3743bdd8aa5d0df45b31ffcd2) - Update spark-fast-tests from 1.3.0 to 3.0.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`f69ea95`](https://github.com/nightscape/spark-excel/commit/f69ea95af0b1a6dc8644717e644620e871d9b519) - Update scalafmt-core from 3.9.7 to 3.9.8 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.30.3] - 2025-05-22
### :bug: Bug Fixes
- [`6a8a0c8`](https://github.com/nightscape/spark-excel/commit/6a8a0c8503915bf155ef8ab271ed9425054ebf25) - 747: Remove decimal points from integer values when usePlainNumberFormat=true *(PR [#948](https://github.com/nightscape/spark-excel/pull/948) by [@liewkaitsan](https://github.com/liewkaitsan))*

### :white_check_mark: Tests
- [`c712f90`](https://github.com/nightscape/spark-excel/commit/c712f90f24e09867b1f8de7c1e738576162a2329) - Check predicate filtering *(commit by [@nightscape](https://github.com/nightscape))*

### :wrench: Chores
- [`494cbca`](https://github.com/nightscape/spark-excel/commit/494cbcaf8da799c8ad649dfdc6c36e82f6332722) - Update scalafmt-core from 3.9.3 to 3.9.4 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`8dc35d1`](https://github.com/nightscape/spark-excel/commit/8dc35d1cf275c0bb2e89ea6a94ed573c48eab280) - Update mill-main from 0.12.8 to 0.12.9 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`3af6e2f`](https://github.com/nightscape/spark-excel/commit/3af6e2f1537fd3e6b049029b9fb6e8cd9cf3f745) - Update poi, poi-ooxml, poi-ooxml-lite from 5.4.0 to 5.4.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`6cd9677`](https://github.com/nightscape/spark-excel/commit/6cd96776ddcce8a891dde71396dbd0934dae9315) - Update mill-main from 0.12.9 to 0.12.10 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`17a314b`](https://github.com/nightscape/spark-excel/commit/17a314b6716555c63377c7a5ff4f4c779e1d5d1a) - Update excel-streaming-reader from 5.0.3 to 5.0.4 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`aee54ac`](https://github.com/nightscape/spark-excel/commit/aee54ac40c3cba41c0e92da7912af4a6e0ca06fd) - Update commons-io from 2.18.0 to 2.19.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`6e447df`](https://github.com/nightscape/spark-excel/commit/6e447df6f156bf17bfbd141106baa4695038cc58) - Update commons-collections4 from 4.4 to 4.5.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`ffd5f08`](https://github.com/nightscape/spark-excel/commit/ffd5f0859298df7f25497d1c67ec93b48be14f81) - Update scalafmt-core from 3.9.4 to 3.9.5 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`046ad55`](https://github.com/nightscape/spark-excel/commit/046ad557fda860ee2468658e66ec3073f7e48491) - Update scalafmt-core from 3.9.5 to 3.9.6 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`b00ce8c`](https://github.com/nightscape/spark-excel/commit/b00ce8c78f5280e65a1088c02d18c952cbfcfff2) - Update mill-main from 0.12.10 to 0.12.11 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`9242f42`](https://github.com/nightscape/spark-excel/commit/9242f4239d1d1b5ff8b1d34596ab68b89ceef2da) - Update mill-main from 0.12.11 to 0.12.13 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.30.2] - 2025-03-12
### :wrench: Chores
- [`da9e98c`](https://github.com/nightscape/spark-excel/commit/da9e98ca68634fdc2b4a9564d29d7218857f4e01) - Update spark-core, spark-hive, spark-sql from 3.5.4 to 3.5.5 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`ab5f308`](https://github.com/nightscape/spark-excel/commit/ab5f308cbb9bda1b1937f42966b22b562b1dfdb8) - Update scalafmt-core from 3.9.1 to 3.9.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c4466bb`](https://github.com/nightscape/spark-excel/commit/c4466bb5febafa8a05f0462cad2d7ab14f768213) - Update scalafmt-core from 3.9.2 to 3.9.3 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.30.1] - 2025-02-26
### :wrench: Chores
- [`2de4598`](https://github.com/nightscape/spark-excel/commit/2de4598eac5767ddf423066849dd8a41dac6bd96) - Update spark-core, spark-hive, spark-sql from 3.5.3 to 3.5.4 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`89ee868`](https://github.com/nightscape/spark-excel/commit/89ee868d4e98794d0ed3c1c1e580d1ca3d7ec0de) - Update log4j-api, log4j-core from 2.24.1 to 2.24.3 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`97efb32`](https://github.com/nightscape/spark-excel/commit/97efb32d3e5126fdb2de2227d5d6fcc418665da7) - Update commons-io from 2.17.0 to 2.18.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`22df678`](https://github.com/nightscape/spark-excel/commit/22df678ebd08d1e72e5582421f23f654a090e509) - Update mill-main from 0.12.4 to 0.12.5 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`8506b1b`](https://github.com/nightscape/spark-excel/commit/8506b1be92f6d4fe849c91b02fbc561c106a1256) - Update xmlbeans from 5.2.1 to 5.2.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`9d14cc7`](https://github.com/nightscape/spark-excel/commit/9d14cc7eb10c1090c202e3398676578d04e4cead) - Update xmlbeans from 5.2.2 to 5.3.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`222c39b`](https://github.com/nightscape/spark-excel/commit/222c39b0ee0f62fb8b25daaf9705a3443d900e5c) - Update commons-codec from 1.17.1 to 1.17.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`d0891e2`](https://github.com/nightscape/spark-excel/commit/d0891e2a5715848b698d6f8d2a0548d7e30a8e91) - Update poi, poi-ooxml, poi-ooxml-lite from 5.3.0 to 5.4.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`349d6c8`](https://github.com/nightscape/spark-excel/commit/349d6c8cd0ec222f70a8e5d3f63ec01cc43d529a) - Update scalafmt-core from 3.8.3 to 3.8.5 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`83fad94`](https://github.com/nightscape/spark-excel/commit/83fad943edf27cfb53fc7d74f0b39b0effa29469) - Update scala-library from 2.13.15 to 2.13.16 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`d8d3bcb`](https://github.com/nightscape/spark-excel/commit/d8d3bcbae58b7c4f7b82384d34feb98e91ef3ae0) - Update excel-streaming-reader from 5.0.2 to 5.0.3 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`9ef8e8f`](https://github.com/nightscape/spark-excel/commit/9ef8e8f8e2093662affe61de008b396566c0f918) - Update cats-core from 2.12.0 to 2.13.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`bd7a087`](https://github.com/nightscape/spark-excel/commit/bd7a0871fd95b938e6f78e7ad9fde5366ffdfd54) - Update scalafmt-core from 3.8.5 to 3.8.6 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`ffbbed4`](https://github.com/nightscape/spark-excel/commit/ffbbed4f3c0bddea75bdacbe45efdf7616e5894f) - Update scala-collection-compat from 2.12.0 to 2.13.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`25ed3ce`](https://github.com/nightscape/spark-excel/commit/25ed3ce3d461d2836971f84b13d2b76e8b1aa1ba) - Update commons-codec from 1.17.2 to 1.18.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`683547a`](https://github.com/nightscape/spark-excel/commit/683547ad7b831bb5894d7319ec9bd6851827a3f7) - Update mill-main from 0.12.5 to 0.12.7 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c92010a`](https://github.com/nightscape/spark-excel/commit/c92010affe2593b3c9a35d0fdbe35649f884cc96) - Update scalafmt-core from 3.8.6 to 3.9.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`aa53d60`](https://github.com/nightscape/spark-excel/commit/aa53d60c9cdb82655de1bf9940d8f3f902240d69) - Update mill-main from 0.12.7 to 0.12.8 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`882719e`](https://github.com/nightscape/spark-excel/commit/882719ed61f9a616929942152b5951b44d2375e4) - Update scalafmt-core from 3.9.0 to 3.9.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`523ec93`](https://github.com/nightscape/spark-excel/commit/523ec93ce4ef2ee7bce415f706d6b2eb2859511e) - Build for Spark 3.4.1 as well *(commit by [@nightscape](https://github.com/nightscape))*


## [v0.20.4] - 2024-06-11
### :white_check_mark: Tests
- [`7cdee65`](https://github.dev/mauch/spark-excel/commit/7cdee65d6c5111f7e62673bb44a5fb2cbd7f1622) - Spark 3 uses Log4j2 *(commit by [@nightscape](https://github.com/nightscape))*

### :wrench: Chores
- [`4e3c030`](https://github.dev/mauch/spark-excel/commit/4e3c0301832f5df991c2fadcf60e3e5900583fb3) - Update spark-core, spark-hive, spark-sql from 3.3.3 to 3.3.4 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`2cb9731`](https://github.dev/mauch/spark-excel/commit/2cb97313155a3cce2b21b3606e2266570f1acd98) - Update log4j-api, log4j-core from 2.22.0 to 2.22.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`46b2081`](https://github.dev/mauch/spark-excel/commit/46b2081684afda2384495aaf644fe6eae6d372eb) - Update poi-shared-strings from 2.7.1 to 2.8.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`891c1c2`](https://github.dev/mauch/spark-excel/commit/891c1c2495fe72bb55116d3757d4d468be8977be) - Update mill-main from 0.11.6 to 0.11.7 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`65192b9`](https://github.dev/mauch/spark-excel/commit/65192b9463ddca6dd36fec8507a568783d6dfcad) - Update scalatest from 3.2.17 to 3.2.18 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`fce7d50`](https://github.dev/mauch/spark-excel/commit/fce7d5000cebac6b01a8b24bec1fea9d939951d1) - Update commons-compress from 1.25.0 to 1.26.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`19b1ebd`](https://github.dev/mauch/spark-excel/commit/19b1ebd6bd12e6ae6ef1b4d83b896a4bd4d4f1ae) - Update commons-codec from 1.16.0 to 1.16.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`e8ff657`](https://github.dev/mauch/spark-excel/commit/e8ff65725861151b6af200250eea24b51306f753) - Update spark-core, spark-hive, spark-sql from 3.5.0 to 3.5.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`d06ba28`](https://github.dev/mauch/spark-excel/commit/d06ba281079d10587b249755b300b0069d9cb6ac) - Update scalafmt-core from 3.7.17 to 3.8.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c036ee2`](https://github.dev/mauch/spark-excel/commit/c036ee2386324ae366085f099d105ad62635e7ee) - Update log4j-api, log4j-core from 2.22.1 to 2.23.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`28cc1fc`](https://github.dev/mauch/spark-excel/commit/28cc1fc329d34bbfe4a9195682665ecdf6e16c67) - Update scala-library from 2.13.12 to 2.13.13 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`f74995b`](https://github.dev/mauch/spark-excel/commit/f74995b346344adc9154b8a2caf24328ccae338f) - Update commons-compress from 1.26.0 to 1.26.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`48c19ac`](https://github.dev/mauch/spark-excel/commit/48c19ac115d449e111fcaf8025d410de0e3a1be1) - Update scala-library from 2.12.18 to 2.12.19 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`13ab3f6`](https://github.dev/mauch/spark-excel/commit/13ab3f6f3b703dce40210dc9433cfadf71a25606) - Update log4j-api, log4j-core from 2.23.0 to 2.23.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`ecdf54c`](https://github.dev/mauch/spark-excel/commit/ecdf54c25802925f5f6dcfd2cd0b64140c1c2285) - Update excel-streaming-reader from 4.2.1 to 4.3.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`e3c1d53`](https://github.dev/mauch/spark-excel/commit/e3c1d5324db7cc617e4e82ff86582488593de667) - Update scalafmt-core from 3.8.0 to 3.8.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`89071ec`](https://github.dev/mauch/spark-excel/commit/89071ec09df09a238c71b1c33aac3f3962ce2670) - Update commons-io from 2.15.1 to 2.16.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`978d1cd`](https://github.dev/mauch/spark-excel/commit/978d1cd060df28582017c978313fc5884a180bb3) - Update commons-io from 2.16.0 to 2.16.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`397a365`](https://github.dev/mauch/spark-excel/commit/397a365c1ee3c806d9da8ed450378bb82d089f8d) - Update scalacheck from 1.17.0 to 1.17.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`313b1d3`](https://github.dev/mauch/spark-excel/commit/313b1d37dfa9fdf5aab59ece54a72bf9e9aacdec) - Update scala-collection-compat from 2.11.0 to 2.12.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`acea137`](https://github.dev/mauch/spark-excel/commit/acea1377d510428e230c11deab009b7b3c5a22f8) - Update scalacheck from 1.17.1 to 1.18.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`cc2e85b`](https://github.dev/mauch/spark-excel/commit/cc2e85b7f837a8ec66731ad96386152822f9d993) - Update spark-core, spark-hive, spark-sql from 3.4.2 to 3.4.3 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`01ac4f5`](https://github.dev/mauch/spark-excel/commit/01ac4f50ef25242c24d60251b207de16a43de5e0) - Enhance issue template to ask people to use newest version *(commit by [@nightscape](https://github.com/nightscape))*
- [`0192e30`](https://github.dev/mauch/spark-excel/commit/0192e305c8a64a60eccc980e9f17729167398aa6) - Update commons-codec from 1.16.1 to 1.17.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`f43f56c`](https://github.dev/mauch/spark-excel/commit/f43f56cb05b1efc20c1165944638a05e8300310a) - Update excel-streaming-reader from 4.3.0 to 4.3.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`65669bd`](https://github.dev/mauch/spark-excel/commit/65669bd49f0b8e16f959b25bec62c91cfe8081f9) - Update scala-library from 2.13.13 to 2.13.14 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`d8e0269`](https://github.dev/mauch/spark-excel/commit/d8e026958ad48336ed5977b9a129df149a7624de) - Update mill-ci-release from 0.1.9 to 0.1.10 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`47d1458`](https://github.dev/mauch/spark-excel/commit/47d1458b38d21507c92a1626fab69e486b4d9d48) - Update commons-compress from 1.26.1 to 1.26.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`f619b1b`](https://github.dev/mauch/spark-excel/commit/f619b1b81c1e6b14c5ff102967373c9893202dea) - Update xmlbeans from 5.2.0 to 5.2.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`eac8a34`](https://github.dev/mauch/spark-excel/commit/eac8a349fc8849b667277765d8dc19fd8cf0526b) - Update cats-core from 2.10.0 to 2.12.0 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.20.3] - 2023-12-06
### :wrench: Chores
- [`83dfb22`](https://github.dev/mauch/spark-excel/commit/83dfb22668b02b03dfd854511c172e3292309377) - Update commons-io from 2.14.0 to 2.15.0 *(PR [#801](https://github.dev/mauch/spark-excel/pull/801) by [@scala-steward](https://github.com/scala-steward))*
- [`3acf3a7`](https://github.dev/mauch/spark-excel/commit/3acf3a7b97942910da99199820e64097bc7fb85d) - Update log4j-api, log4j-core from 2.21.1 to 2.22.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`3918a56`](https://github.dev/mauch/spark-excel/commit/3918a56507b2b97be288dd56052851ae7e4d16fe) - Update scalafmt-core from 3.7.16 to 3.7.17 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c84832c`](https://github.dev/mauch/spark-excel/commit/c84832cc47a3a9be5861d1303c2ebba11d0fb7cc) - Update xmlbeans from 5.1.1 to 5.2.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`01a2be7`](https://github.dev/mauch/spark-excel/commit/01a2be7780c1120e75dd8bf1aa9b054a2f641178) - Update poi, poi-ooxml, poi-ooxml-lite from 5.2.4 to 5.2.5 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`8bf8176`](https://github.dev/mauch/spark-excel/commit/8bf8176cf7159c38bd0f32eaf72ede23b7e5f708) - Update poi-shared-strings from 2.7.0 to 2.7.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`394243d`](https://github.dev/mauch/spark-excel/commit/394243d91d6ae7ad59370dbdae3ec6f1648e2765) - Update excel-streaming-reader from 4.2.0 to 4.2.1 *(PR [#811](https://github.dev/mauch/spark-excel/pull/811) by [@scala-steward](https://github.com/scala-steward))*
- [`b44806d`](https://github.dev/mauch/spark-excel/commit/b44806d63b8eb29c531d9e7394d69af9458e22c2) - Update commons-compress from 1.24.0 to 1.25.0 *(PR [#805](https://github.dev/mauch/spark-excel/pull/805) by [@scala-steward](https://github.com/scala-steward))*
- [`67e69ab`](https://github.dev/mauch/spark-excel/commit/67e69ab6f41109e364f88c87eb421d167c15ed3b) - Update mill-main from 0.11.5 to 0.11.6 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`4ae7658`](https://github.dev/mauch/spark-excel/commit/4ae76584af0ca4fc05513b5a0d690c7deb32fcac) - Update commons-io from 2.15.0 to 2.15.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`d35d8b4`](https://github.dev/mauch/spark-excel/commit/d35d8b45b28e89a29b9ee34cb6edd8d90a025d70) - Update spark-core, spark-hive, spark-sql from 3.4.1 to 3.4.2 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.20.2] - 2023-11-14
### :bug: Bug Fixes
- [`af8172a`](https://github.dev/mauch/spark-excel/commit/af8172a68049a8e26fc4657bec539f94e982476c) - Fix 3.5.0 compile issues *(commit by [@nightscape](https://github.com/nightscape))*

### :wrench: Chores
- [`1f33039`](https://github.dev/mauch/spark-excel/commit/1f330396c6d1b665362ebf94726a8b015e62cc35) - Update mill-main from 0.11.4 to 0.11.5 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`132f202`](https://github.dev/mauch/spark-excel/commit/132f202c393538eacc67e62a30ae57c9d4799cad) - Update excel-streaming-reader from 4.1.2 to 4.2.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`3ddb768`](https://github.dev/mauch/spark-excel/commit/3ddb768ecff7591293956944eb3611ac26021afb) - Update excel-streaming-reader from 4.1.2 to 4.2.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`037f34b`](https://github.dev/mauch/spark-excel/commit/037f34b69743388e1d5a0f5fa1d667a0a43e946e) - Update poi-shared-strings from 2.6.1 to 2.7.0 *(PR [#791](https://github.dev/mauch/spark-excel/pull/791) by [@scala-steward](https://github.com/scala-steward))*
- [`5e94a11`](https://github.dev/mauch/spark-excel/commit/5e94a11220adc7e241f1815a5151578533e1c788) - Update poi, poi-ooxml, poi-ooxml-lite from 5.2.3 to 5.2.4 *(PR [#793](https://github.dev/mauch/spark-excel/pull/793) by [@scala-steward](https://github.com/scala-steward))*
- [`775611b`](https://github.dev/mauch/spark-excel/commit/775611bfa7d05d795abf5991031c4e3bcbaa4cb1) - Update commons-io from 2.13.0 to 2.14.0 *(PR [#792](https://github.dev/mauch/spark-excel/pull/792) by [@scala-steward](https://github.com/scala-steward))*
- [`30bd048`](https://github.dev/mauch/spark-excel/commit/30bd04898d8c1c11b968112ba9a5ec8b54261516) - Update log4j-api, log4j-core from 2.20.0 to 2.21.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`463fd87`](https://github.dev/mauch/spark-excel/commit/463fd87dde28b8c91801c68d807c4ef1aa0ade3b) - Update scalafmt-core from 3.7.14 to 3.7.15 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`508116e`](https://github.dev/mauch/spark-excel/commit/508116e7252c5672e0a5afe5c134c1d7bf697f45) - Update log4j-api, log4j-core from 2.21.0 to 2.21.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c1a385f`](https://github.dev/mauch/spark-excel/commit/c1a385fe807c615673238c6bbdf69df87383c21d) - Update scalafmt-core from 3.7.15 to 3.7.16 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.20.1] - 2023-09-28
### :wrench: Chores
- [`faeefbd`](https://github.dev/mauch/spark-excel/commit/faeefbd655799a0d3202825c88993d1640e54a89) - Update mill to 0.11.4 *(commit by [@nightscape](https://github.com/nightscape))*


## [v0.20.0] - 2023-09-19
### :wrench: Chores
- [`f965333`](https://github.dev/mauch/spark-excel/commit/f965333b179ac623cf9ddd882b40715bf3579062) - Update scalafmt-core from 3.7.4 to 3.7.11 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`d26f939`](https://github.dev/mauch/spark-excel/commit/d26f939646b805beff0052834beb1ab9902816b4) - Update scala-collection-compat from 2.10.0 to 2.11.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c9d40b7`](https://github.dev/mauch/spark-excel/commit/c9d40b777b71f642f314e4fa8d70a4413c8117b2) - Update commons-codec from 1.15 to 1.16.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`3d47bd3`](https://github.dev/mauch/spark-excel/commit/3d47bd37e49671b734c10d5116601a6f71e2fced) - Update poi-shared-strings from 2.5.6 to 2.6.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`be92459`](https://github.dev/mauch/spark-excel/commit/be924599e944e3782b74f47b69a1a95251e8bd52) - Update excel-streaming-reader from 4.0.5 to 4.1.0 *(PR [#761](https://github.dev/mauch/spark-excel/pull/761) by [@scala-steward](https://github.com/scala-steward))*
- [`922458a`](https://github.dev/mauch/spark-excel/commit/922458af6fbb479b9567ce424e15dda7d9ca68c2) - Update scalafmt-core from 3.7.11 to 3.7.12 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`e3419cb`](https://github.dev/mauch/spark-excel/commit/e3419cb251806c8b95d1e4a285e14e40e9664fde) - Update curvesapi from 1.07 to 1.08 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`80834d9`](https://github.dev/mauch/spark-excel/commit/80834d9c0cc245db3deacf573844ea99baa25311) - Update cats-core from 2.9.0 to 2.10.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c412e40`](https://github.dev/mauch/spark-excel/commit/c412e400faae412473aa78c2ab8f41dc5295a12e) - Update poi-shared-strings from 2.6.0 to 2.6.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`c83ab2a`](https://github.dev/mauch/spark-excel/commit/c83ab2a16de58faf5f14b9cb6950eee6360169b9) - Update excel-streaming-reader from 4.1.0 to 4.1.1 *(PR [#768](https://github.dev/mauch/spark-excel/pull/768) by [@scala-steward](https://github.com/scala-steward))*
- [`1d5344d`](https://github.dev/mauch/spark-excel/commit/1d5344d13dc13868f6eacf584bf5a4f3c665b9e9) - Update spark-core, spark-hive, spark-sql from 3.3.2 to 3.3.3 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`f3d5212`](https://github.dev/mauch/spark-excel/commit/f3d5212145c273fdc6a0efc0021fbbdea6c2c04c) - Update scalafmt-core from 3.7.12 to 3.7.13 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`e14f473`](https://github.dev/mauch/spark-excel/commit/e14f473b6f158603d77c91e843c9fd376f4a483a) - Update mill-main from 0.11.1 to 0.11.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`111648e`](https://github.dev/mauch/spark-excel/commit/111648ee8cb009abd472b9971c4a3b33a5ca1b8b) - Update commons-compress from 1.23.0 to 1.24.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`a302268`](https://github.dev/mauch/spark-excel/commit/a302268fa56007766e89ad76fea0443ea90cd79d) - Update scalatest from 3.2.16 to 3.2.17 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`f632e72`](https://github.dev/mauch/spark-excel/commit/f632e722b850bdb72d85adbabd704112793e1d45) - Update scalafmt-core from 3.7.13 to 3.7.14 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`e133acb`](https://github.dev/mauch/spark-excel/commit/e133acb45e6542046de5adf4d355a0ca8622fe6e) - Update SparseBitSet from 1.2 to 1.3 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`5031c9b`](https://github.dev/mauch/spark-excel/commit/5031c9b06e342e3a396ca68d9d8801b89378d309) - Update scala-library from 2.13.11 to 2.13.12 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`596c1a3`](https://github.dev/mauch/spark-excel/commit/596c1a30a0be7c34f1d7d03652a1d395f32a9c18) - Update excel-streaming-reader from 4.1.1 to 4.1.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`8d6015d`](https://github.dev/mauch/spark-excel/commit/8d6015d404c9651318651b88ac5b30feb750abdf) - Update mill-main from 0.11.2 to 0.11.3 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`0174550`](https://github.dev/mauch/spark-excel/commit/0174550041b520056217cfa8aac277ec070ce03b) - Update spark-core, spark-hive, spark-sql from 3.4.1 to 3.5.0 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.19.0] - 2023-08-01
### :wrench: Chores
- [`ff059db`](https://github.dev/mauch/spark-excel/commit/ff059dbb02761910d69446f6aec00192d998e2ac) - Update spark-core, spark-hive, spark-sql from 3.2.3 to 3.2.4 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`ba5a122`](https://github.dev/mauch/spark-excel/commit/ba5a1229bf21df8d4ef718d3f2789250104416f5) - Update scala-collection-compat from 2.9.0 to 2.10.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`406ecc2`](https://github.dev/mauch/spark-excel/commit/406ecc23dc17175a9de9705dbdd093c5a728426d) - Update scalacheck-1-15 from 3.2.11.0 to 3.2.14.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`5c9219e`](https://github.dev/mauch/spark-excel/commit/5c9219e80be2d5da6aadf19108c72787b452b421) - Update scalatest from 3.2.15 to 3.2.16 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`2272117`](https://github.dev/mauch/spark-excel/commit/22721173efa4f646bd7024a9dc8cab28126c3636) - Update commons-io from 2.11.0 to 2.12.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`1fa2f55`](https://github.dev/mauch/spark-excel/commit/1fa2f55876919fa563ffd04417b4f4b64909cd82) - Update scalafmt-core from 3.7.3 to 3.7.4 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`2caa3ee`](https://github.dev/mauch/spark-excel/commit/2caa3ee3d15c0e3cc2e3506e99880731c4de81d4) - Update scala-library from 2.13.10 to 2.13.11 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`ed7e89c`](https://github.dev/mauch/spark-excel/commit/ed7e89c6420ad4f7dc38cc9f8f005278abca9467) - Update scala-library from 2.12.17 to 2.12.18 *(PR [#745](https://github.dev/mauch/spark-excel/pull/745) by [@scala-steward](https://github.com/scala-steward))*
- [`4b55f83`](https://github.dev/mauch/spark-excel/commit/4b55f8391299760e261c52a927cfea577a5a6a6b) - Update commons-io from 2.12.0 to 2.13.0 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.18.6] - 2023-04-03
### :wrench: Chores
- [`a1d3d30`](https://github.dev/mauch/spark-excel/commit/a1d3d3011658b4ed29313d8be3beba694493cdf5) - Update sbt-dependency-tree from 1.7.1 to 1.7.3 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`db92f01`](https://github.dev/mauch/spark-excel/commit/db92f011f1a4d6a1ba36b937457ddadb06a60fbb) - Update scalatest from 3.2.14 to 3.2.15 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`708ccfa`](https://github.dev/mauch/spark-excel/commit/708ccfa259472b7febcdf66510f52ee882574e83) - Update scalafmt-core from 3.6.1 to 3.7.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`5b44894`](https://github.dev/mauch/spark-excel/commit/5b448946579c573d720c912167a54cfb80e8d7a5) - Update scalafmt-core from 3.7.0 to 3.7.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`4db6f13`](https://github.dev/mauch/spark-excel/commit/4db6f13fb29e455701abce7fa13c87dbf198851a) - Update spark-core, spark-hive, spark-sql from 3.3.1 to 3.3.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`71daefa`](https://github.dev/mauch/spark-excel/commit/71daefa6fcda18c789bf6d72267a88d1f579c493) - Update sbt-assembly from 2.1.0 to 2.1.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`786b103`](https://github.dev/mauch/spark-excel/commit/786b10393b62dbb8d2f1396601a5c9e032a450ef) - Update sbt-assembly from 2.1.0 to 2.1.1 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`b91df24`](https://github.dev/mauch/spark-excel/commit/b91df2405b88dd10c58a293a2350beb80a05269e) - Update scalafmt-core from 3.7.1 to 3.7.2 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`eb21b38`](https://github.dev/mauch/spark-excel/commit/eb21b38bcb11d681f2847369699ab97f7cf30c34) - Update log4j-api, log4j-core from 2.19.0 to 2.20.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`35a5b9b`](https://github.dev/mauch/spark-excel/commit/35a5b9b8d67d133345040ab642a897cba1f6b519) - Update commons-compress from 1.22 to 1.23.0 *(commit by [@scala-steward](https://github.com/scala-steward))*
- [`f2b74c6`](https://github.dev/mauch/spark-excel/commit/f2b74c6ffca4437e2995c7c352e1a7399f913939) - Update scalafmt-core from 3.7.2 to 3.7.3 *(commit by [@scala-steward](https://github.com/scala-steward))*


## [v0.18.5] - 2022-11-09
### :sparkles: New Features
- [`db65e19`](https://github.dev/mauch/spark-excel/commit/db65e192424456577ddd61c9ecf584b2a540135b) - Support Spark 3.3.X *(PR [#679](https://github.dev/mauch/spark-excel/pull/679) by [@christianknoepfle](https://github.com/christianknoepfle))*

### :recycle: Refactors
- [`79e398e`](https://github.dev/mauch/spark-excel/commit/79e398e6434b59bfd9932c784498d21b1e8c7c7c) - Rename package v2.excel to excel.v2 *(commit by [@nightscape](https://github.com/nightscape))*


## [v0.18.4] - 2022-11-07
### :sparkles: New Features
- [`4ceca4f`](https://github.dev/mauch/spark-excel/commit/4ceca4f18434652a9ecaab076ea381ca927588d6) - V2 streaming read *(PR [#653](https://github.dev/mauch/spark-excel/pull/653) by [@pjfanning](https://github.com/pjfanning))*

### :wrench: Chores
- [`b86ce12`](https://github.dev/mauch/spark-excel/commit/b86ce1267c4831e64766f7172a63d136457a2a42) - Update scalafmt-core from 3.5.9 to 3.6.1 *(PR [#678](https://github.dev/mauch/spark-excel/pull/678) by [@scala-steward](https://github.com/scala-steward))*
- [`d09d232`](https://github.dev/mauch/spark-excel/commit/d09d23294ecfcb9894a8e3d7c584c011f9c042e8) - Update scalatest from 3.2.13 to 3.2.14 *(PR [#661](https://github.dev/mauch/spark-excel/pull/661) by [@scala-steward](https://github.com/scala-steward))*
- [`2344853`](https://github.dev/mauch/spark-excel/commit/2344853b1f7e14e29118a66985c546f547dddc0e) - Update poi-shared-strings from 2.5.4 to 2.5.5 *(PR [#659](https://github.dev/mauch/spark-excel/pull/659) by [@scala-steward](https://github.com/scala-steward))*
- [`1cd676e`](https://github.dev/mauch/spark-excel/commit/1cd676e6a14fb7e6ca0c9d0f7534526e4f7b57ae) - Update sbt-assembly from 1.2.0 to 2.0.0 *(PR [#665](https://github.dev/mauch/spark-excel/pull/665) by [@scala-steward](https://github.com/scala-steward))*
- [`ed97118`](https://github.dev/mauch/spark-excel/commit/ed97118a1ba7df720c18971d5c2e9635d0a8e0bb) - Update excel-streaming-reader from 4.0.2 to 4.0.4 *(PR [#670](https://github.dev/mauch/spark-excel/pull/670) by [@scala-steward](https://github.com/scala-steward))*
- [`7c96184`](https://github.dev/mauch/spark-excel/commit/7c96184398cf4e190208a61c187e06353d739f2d) - Update commons-compress from 1.21 to 1.22 *(PR [#676](https://github.dev/mauch/spark-excel/pull/676) by [@scala-steward](https://github.com/scala-steward))*


## [v0.18.0] - 2022-08-29
### :wrench: Chores
- [`64521bb`](https://github.dev/mauch/spark-excel/commit/64521bb6f4a9c763d9ed7d4ff8689dfc7c44bbf8) - Update base version *(commit by [@nightscape](https://github.com/nightscape))*

0.17.0
======
- Feature: Add PlainNumberFormat that does not round or use scientific notations for long numbers.
           Can be enabled by setting `usePlainNumberFormat=true` when reading the excel file. 
- Bugfix: Fixed SaveMode.Overwrite and SaveMode.Append for V2 API and spark >=3.0.1 
- Feature: Writing partitioned file structure for V2 API and spark >=3.0.1

0.13.2
======
- Change: Switch to the better maintained https://github.com/pjfanning/excel-streaming-reader
- Bugfix: https://github.dev/mauch/spark-excel/pull/229

0.13.1
======
- Bugfix: https://github.dev/mauch/spark-excel/pull/215

0.13.0
======
- Change: Rename `useHeader` option to `header` in order to better align with Spark's CSV reader.

0.12.6
======
- Bugfix: Properly handle empty spreadsheets

0.12.5
======
- Feature: Add `sheetNames' in shaded Workbook

0.12.4
======
- Bugfix: Shade xlsx-streamer. Should fix https://github.dev/mauch/spark-excel/issues/135

0.12.2
======
- Bugfix: Properly handle empty header cells (they get names like `_c1`)
- Bugfix: Properly read non-String cells in a sheet without headers

0.12.1
======
- Change: Update POI to 4.1.0 and several other dependencies
- Bugfix: The Scala 2.12 version now actually fixes https://github.dev/mauch/spark-excel/issues/93

0.12.0
======
- Change: Cross-build for Scala 2.11 and 2.12
- Bugfix: Bundle and shade commons-compress to prevent exceptions at runtime (fixes https://github.dev/mauch/spark-excel/issues/93)

0.11.1
======
- Bugfix: Make `dataAddress` actually optional.

0.11.0
======
- Change: `dataAddress` as uniform way to specify where to read data from / write data to.
  Remove now obsolete `sheetName`, `startColumn`, `endColumn`, `skipFirstRows`.
- Feature: Append to existing files.
  Only the range implicitly or explicitly specified via `dataAddress` will be overwritten.
- Change: Remove `preHeaderLines`.
  This is superseded by writing into a file that contains all the required pre-headers and footers.

0.10.1
======
- Bugfix: Shade commons-compress. Fixes https://github.dev/mauch/spark-excel/issues/93

0.10.0
======
- Change: Update to Apache POI 4.0.0

0.9.18
======
- Feature: Add `workbookPassword` option for reading encrypted excel spreadsheets

0.9.17
======
- Bugfix: Handle multi-line column headers properly

0.9.16
======
- Bugfix: Improve handling of columns where the first row doesn't contain any data
- Feature: Add `preHeader` option for writing rows/cells before the column headers
- Feature: Add `skipFirstRows` option for skipping rows before the column headers

0.9.15
=====
- Feature: Add handling of floats

0.9.12
=====
- Feature: Improve performance by upgrading dependencies and instantiating date formatting lazily

0.9.11
=====
- Bugfix: Infer schema for FORMULA cells

0.9.10
=====
- Bugfix: Make sure files are closed after reading

0.9.9
=====
- Feature: Added support for FORMULA cells when typing to String or Numeric types

0.9.8
=====
- Bugfix: Shade Jackson dependency to avoid version conflicts

0.9.7
=====
- Feature: `excerptSize` option determines how many rows to read when inferring schema

0.9.6
=====
- Feature: Read file using streaming by specifying `maxRowsInMemory`

0.9.5
=====
- Feature: Serialize BigDecimals

0.9.4
=====
- Feature: Detect date formatted columns when inferring schema #28
- Internal: Use scalafmt for code formatting

0.9.2 & 0.9.3
=============
- Feature: Reading and writing timestamps

0.9.1
=====
- Bugfix: `null` values in DataFrames are serialized as empty Strings. Thanks to @slehan

0.9.0
=====
- Feature: Writing Excel files
- Change: Providing the path to the file is now either done via `.option("path", thePath)` or `.load(thePath)`

0.8.6
=====
- Change: Some previously required parameters are now optional and have a default

0.8.5
=====
- Feature: Respecting user-provided schema
- Bugfix: Several fixes to parsing



[v0.18.0]: https://github.dev/mauch/spark-excel/compare/v0.18.0-beta2...v0.18.0

[v0.18.4]: https://github.dev/mauch/spark-excel/compare/v0.18.3-beta1...v0.18.4
[v0.18.5]: https://github.dev/mauch/spark-excel/compare/v0.18.4...v0.18.5
[v0.18.6]: https://github.dev/mauch/spark-excel/compare/v0.18.6-beta1...v0.18.6
[v0.19.0]: https://github.dev/mauch/spark-excel/compare/v0.18.7...v0.19.0
[v0.20.0]: https://github.dev/mauch/spark-excel/compare/v0.19.0...v0.20.0
[v0.20.1]: https://github.dev/mauch/spark-excel/compare/v0.20.0...v0.20.1
[v0.20.2]: https://github.dev/mauch/spark-excel/compare/v0.20.1...v0.20.2
[v0.20.3]: https://github.dev/mauch/spark-excel/compare/v0.20.2...v0.20.3
[v0.20.4]: https://github.dev/mauch/spark-excel/compare/v0.20.3...v0.20.4
[v0.30.1]: https://github.com/nightscape/spark-excel/compare/v0.30.0...v0.30.1
[v0.30.2]: https://github.com/nightscape/spark-excel/compare/v0.30.1...v0.30.2
[v0.30.3]: https://github.com/nightscape/spark-excel/compare/v0.30.2...v0.30.3
[v0.31.0]: https://github.com/nightscape/spark-excel/compare/v0.30.4...v0.31.0
[v0.32.0]: https://github.com/nightscape/spark-excel/compare/v0.31.2...v0.32.0
