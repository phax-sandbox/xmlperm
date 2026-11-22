<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="t" uri="urn:t"/>
  <pattern>
    <rule context="t:Doc">
      <assert id="L-01" test="count(t:Line) &lt;= 1001">The count limit is too large</assert>
      <assert id="L-02" test="count(t:Line) &lt;= 99999999999">The count limit does not fit into an int</assert>
      <assert id="L-03" test="string-length(substring-after(t:Amount, '.')) &lt;= 101">The decimals limit is too large</assert>
      <assert id="L-04" test="string-length(substring-after(t:Amount, '.')) &lt;= 100">The largest decimals limit</assert>
      <assert id="D-01" test="exists(t:Code)">The first assertion with this ID</assert>
      <assert id="D-01" test="exists(t:Note)">The second assertion with this ID</assert>
    </rule>
  </pattern>
</schema>
