<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="t" uri="urn:t"/>
  <pattern>
    <rule context="t:Doc">
      <assert id="C-01" test="exists(t:Code) or exists(t:Other)">One of two elements</assert>
      <assert id="C-02" test="not(t:Note) or string-length(t:Note) &lt;= 20">A part without a supported form</assert>
      <assert id="C-03" test="exists(t:Code) and exists(t:Note)">Both elements</assert>
      <assert id="C-04" test="(self::t:Doc and contains(' A B ', concat(' ', normalize-space(t:Code), ' '))) or (self::t:Other and contains(' X ', concat(' ', normalize-space(t:Code), ' ')))">A guarded code list</assert>
      <assert id="C-05" test="(exists(t:Code) and exists(t:Note)) or (not(t:Code) and exists(t:Note)) or not(t:Note)">Always true</assert>
      <assert id="C-06" test="exists(t:Code) or exists(t:Note)">Two branches hold</assert>
    </rule>
  </pattern>
</schema>
