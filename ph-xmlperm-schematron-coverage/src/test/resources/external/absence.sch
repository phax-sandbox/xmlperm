<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="t" uri="urn:t"/>
  <pattern>
    <rule context="/t:Doc">
      <assert id="A-01" test="not(t:Opt)">An optional element</assert>
      <assert id="A-02" test="not(t:Party/t:Address/t:Country)">A missing path with required content</assert>
      <assert id="A-03" test="not((t:Line|t:Other)/t:Note)">A union step, the first element exists</assert>
      <assert id="A-04" test="not(t:ID/@scheme)">A missing attribute</assert>
      <assert id="A-05" test="not(t:Tail)">The last element of the sequence</assert>
      <assert id="A-06" test="not(t:B)">The other alternative of a choice</assert>
      <assert id="A-07" test="not(t:Strict)">A required strict wildcard</assert>
      <assert id="A-08" test="not(//t:Missing/t:X)">No element of the path exists</assert>
      <assert id="A-09" test="not(t:Unknown)">Not declared</assert>
    </rule>
  </pattern>
</schema>
