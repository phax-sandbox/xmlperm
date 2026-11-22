<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="s" uri="urn:s"/>
  <pattern>
    <rule context="/s:Doc">
      <assert id="S-01" test="xs:decimal(s:Total) = sum(s:Line/xs:decimal(s:Amount))">A sum</assert>
      <assert id="S-02" test="(s:Charge and xs:decimal(s:Grand) = xs:decimal(s:Total) + xs:decimal(s:Charge)) or (not(s:Charge) and xs:decimal(s:Grand) = xs:decimal(s:Total))">Guarded branches</assert>
      <assert id="S-03" test="every $t in s:Total satisfies xs:decimal($t) = sum(s:Line/xs:decimal(s:Amount))">Variables</assert>
      <assert id="S-04" test="xs:decimal(s:Grand) = 1 or exists(s:Total)">An equation that does not hold</assert>
      <assert id="S-05" test="xs:decimal(s:Total) = 30">An equation without input</assert>
    </rule>
  </pattern>
</schema>
