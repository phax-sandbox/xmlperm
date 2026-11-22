<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="t" uri="urn:t"/>
  <ns prefix="xs" uri="http://www.w3.org/2001/XMLSchema"/>
  <pattern id="main">
    <rule context="t:Doc">
      <assert id="R-01" test="exists(t:Code)">A code is required</assert>
      <assert id="R-02" test="normalize-space(t:ID) != ''">The ID must not be empty</assert>
      <assert id="R-03" test="(not(contains(normalize-space(t:Code), ' ')) and contains(' A B C ', concat(' ', normalize-space(t:Code), ' ')))">The code must be A, B or C</assert>
      <assert id="R-04" test="string-length(substring-after(t:Amount, '.')) &lt;= 2">At most two decimals</assert>
      <assert id="R-05" test="t:Amount &gt;= 0">The amount must not be negative</assert>
      <assert id="R-06" test="count(t:Line) &lt;= 2">At most two lines</assert>
      <assert id="R-07" test="count(t:Note) = 1">Exactly one note</assert>
      <assert id="R-08" test="t:ID != 'X' or t:Code = 'Z'">A compound test</assert>
      <assert test="t:ID">Without ID</assert>
      <report id="R-11" test="t:ID = 'X'">A report</report>
      <assert id="R-12" test="t:ID = 'nope'">Fires for the input</assert>
      <assert id="R-14" test="xs:decimal(t:Amount) &lt;= 1000">A comparison of the decimal value</assert>
    </rule>
    <rule context="t:Doc">
      <assert id="R-13" test="t:ID">An earlier rule of the pattern matches</assert>
    </rule>
  </pattern>
  <pattern>
    <rule context="t:Missing">
      <assert id="R-09" test="t:ID">No such node</assert>
    </rule>
  </pattern>
</schema>
