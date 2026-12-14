Spark-excel Source Code Structure
=================================

Spark-excel, under the hood, there are two implementations. From spark-excel 0.14.0 we added spark-excel V2, which uses Spark Data Source API V2.

These two implementations are compatible with each other in terms of options and behavior. However, there are features from spark-excel V2 that are not available in original spark-excel implementation, or example: loading multiple Excel files, corrupted record handling eg.

Spark DataSource API V2 is still under development, since spark 2.3. And to keep spark-excel V2 code to minimum, spark-excel V2 heavily relies on utilities and improvements of each upstream spark version.

Code that differs between Spark versions is selected at compile time with `@ifdef` flags, declared per Spark version range in [build.mill](../build.mill).
