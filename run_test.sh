./gradlew test --tests 'com.kyzegs.php.ContextMapGenerationFixtureTest.testNamePrefixChangesAggregateAndTypeNames' 2>&1
cat build/reports/tests/test/classes/com.kyzegs.php.ContextMapGenerationFixtureTest.html | grep -o '.*WriteOrder.*' 
