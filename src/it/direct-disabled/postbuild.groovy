File deps = new File(basedir, 'target/deps.txt')
assert deps.exists()
String text = deps.text
// direct pass is turned off: the declared log4j dependency is untouched
assert text.contains('log4j:log4j:jar:1.2.17')
assert !text.contains('reload4j')
// transitive handling is unchanged by the flag
assert text.contains('org.hamcrest:hamcrest:jar:2.2')
assert !text.contains('hamcrest-core')

String log = new File(basedir, 'build.log').text
assert log.contains('org.hamcrest:hamcrest-core:1.3 -> org.hamcrest:hamcrest:2.2 (transitive via junit:junit)')
assert !log.contains('log4j:log4j:1.2.17 -> ch.qos.reload4j:reload4j:1.2.26')
