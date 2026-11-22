/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlperm.core.mutator;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.base.string.StringHelper;
import com.helger.base.string.XmlWhitespace;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * Mutator <code>datetime</code>: replaces date and time character content
 * (<code>xs:date</code>, <code>xs:dateTime</code>, <code>xs:time</code>, <code>xs:gYear</code>,
 * <code>xs:gYearMonth</code>) with values around the limits (<code>boundary</code>), other
 * spellings of the same value (<code>lexical</code>), the value with and without a timezone
 * (<code>timezone</code>; with the XSD 1.1 facet explicitTimezone the forbidden form is known to be
 * invalid), values that are no value of the type
 * (<code>invalid</code>) and values derived from the current value (<code>relative</code>). The
 * type and limits come from the parameters or the schema type of the target; without either, the
 * type is guessed from the current value and the invalid values are not known to be invalid.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class DateTimeMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "datetime";

  private static final String PARAM_MODE = "mode";
  /** The key <code>type</code> */
  public static final String PARAM_TYPE = "type";
  /** The key <code>min-inclusive</code> */
  public static final String PARAM_MIN_INCLUSIVE = "min-inclusive";
  /** The key <code>max-inclusive</code> */
  public static final String PARAM_MAX_INCLUSIVE = "max-inclusive";
  /** The key <code>min-exclusive</code> */
  public static final String PARAM_MIN_EXCLUSIVE = "min-exclusive";
  /** The key <code>max-exclusive</code> */
  public static final String PARAM_MAX_EXCLUSIVE = "max-exclusive";
  /** The key <code>explicit-timezone</code> */
  public static final String PARAM_EXPLICIT_TIMEZONE = "explicit-timezone";

  private static final String TZ_REQUIRED = "required";
  private static final String TZ_PROHIBITED = "prohibited";
  private static final String TZ_OPTIONAL = "optional";

  private static final String MODE_BOUNDARY = "boundary";
  private static final String MODE_LEXICAL = "lexical";
  private static final String MODE_INVALID = "invalid";
  private static final String MODE_RELATIVE = "relative";
  private static final String MODE_TIMEZONE = "timezone";
  private static final ICommonsList <String> ALL_MODES = new CommonsArrayList <> (MODE_BOUNDARY,
                                                                                 MODE_LEXICAL,
                                                                                 MODE_TIMEZONE,
                                                                                 MODE_INVALID,
                                                                                 MODE_RELATIVE);

  /** The timezones added to a value without one: UTC, both directions, and the extremes */
  private static final String [] ADDED_TIMEZONES = { "Z", "+01:00", "-05:00", "+14:00", "-14:00" };

  /** The supported types with their XML Schema names */
  private enum EType
  {
    DATE ("date"),
    DATE_TIME ("dateTime"),
    TIME ("time"),
    G_YEAR ("gYear"),
    G_YEAR_MONTH ("gYearMonth");

    private final String m_sName;

    EType (@NonNull @Nonempty final String sName)
    {
      m_sName = sName;
    }

    @NonNull
    @Nonempty
    String getName ()
    {
      return m_sName;
    }
  }

  private static final String TZ = "(Z|[+-]\\d{2}:\\d{2})?";
  private static final Pattern PATTERN_DATE = Pattern.compile ("(\\d{4})-(\\d{2})-(\\d{2})" + TZ);
  private static final Pattern PATTERN_DATE_TIME = Pattern.compile ("(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})(\\.\\d+)?" +
                                                                    TZ);
  private static final Pattern PATTERN_TIME = Pattern.compile ("(\\d{2}):(\\d{2}):(\\d{2})(\\.\\d+)?" + TZ);
  private static final Pattern PATTERN_G_YEAR = Pattern.compile ("(\\d{4})" + TZ);
  private static final Pattern PATTERN_G_YEAR_MONTH = Pattern.compile ("(\\d{4})-(\\d{2})" + TZ);

  /**
   * A parsed value: all types are mapped onto a date and time (a time on 2000-01-01, a year on
   * January 1st, a month on its first day).
   *
   * @param type
   *        The type.
   * @param base
   *        The date and time.
   * @param fraction
   *        The fractional seconds as written including the dot, or empty.
   * @param tz
   *        The timezone as written, or empty.
   */
  private record Value (@NonNull EType type, @NonNull LocalDateTime base, @NonNull String fraction, @NonNull String tz)
  {
    @NonNull
    Value with (@NonNull final LocalDateTime aBase)
    {
      return new Value (type, aBase, fraction, tz);
    }

    @NonNull
    Value withTz (@NonNull final String sTz)
    {
      return new Value (type, base, fraction, sTz);
    }

    @NonNull
    Value withFraction (@NonNull final String sFraction)
    {
      return new Value (type, base, sFraction, tz);
    }
  }

  /**
   * A limit of the value space.
   *
   * @param key
   *        The parameter key, used as variant name.
   * @param value
   *        The limit.
   * @param lower
   *        <code>true</code> for a lower limit.
   * @param inclusive
   *        <code>true</code> if the limit itself is allowed.
   */
  private record Limit (@NonNull @Nonempty String key, @NonNull Value value, boolean lower, boolean inclusive)
  {}

  /**
   * Constructor
   */
  public DateTimeMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces date and time character content with boundary, lexical, invalid and relative values",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_MODE,
                                                                     "Comma separated variant kinds: boundary, lexical, timezone, invalid, relative (default: all applicable)"),
                                    MutatorParam.optional (PARAM_TYPE,
                                                           "The type: date, dateTime, time, gYear or gYearMonth (default: from the schema, else guessed from the current value)"),
                                    MutatorParam.optional (PARAM_MIN_INCLUSIVE, "The inclusive lower limit"),
                                    MutatorParam.optional (PARAM_MAX_INCLUSIVE, "The inclusive upper limit"),
                                    MutatorParam.optional (PARAM_MIN_EXCLUSIVE, "The exclusive lower limit"),
                                    MutatorParam.optional (PARAM_MAX_EXCLUSIVE, "The exclusive upper limit"),
                                    MutatorParam.optional (PARAM_EXPLICIT_TIMEZONE,
                                                           "required, prohibited or optional, like the XSD 1.1 facet explicitTimezone (default: from the schema)")));
  }

  @Nullable
  private static EType _getTypeOfName (@Nullable final String sName)
  {
    for (final EType e : EType.values ())
      if (e.getName ().equalsIgnoreCase (sName))
        return e;
    return null;
  }

  private static boolean _isValidTz (@NonNull final String sTz)
  {
    if (sTz.isEmpty () || "Z".equals (sTz))
      return true;
    final int nHours = Integer.parseInt (sTz.substring (1, 3));
    final int nMinutes = Integer.parseInt (sTz.substring (4, 6));
    return nMinutes <= 59 && (nHours < 14 || nHours == 14 && nMinutes == 0);
  }

  @NonNull
  private static String _group (@NonNull final Matcher aMatcher, final int nGroup)
  {
    final String s = aMatcher.group (nGroup);
    return s == null ? "" : s;
  }

  private static int _int (@NonNull final Matcher aMatcher, final int nGroup)
  {
    return Integer.parseInt (aMatcher.group (nGroup));
  }

  /**
   * @return The parsed value, or <code>null</code> if it is not a computable value of the type
   *         (wrong syntax, impossible date, more than 4 year digits, negative years, 24:00:00).
   */
  @Nullable
  private static Value _parse (@NonNull final EType eType, @NonNull final String sRaw)
  {
    final String s = XmlWhitespace.collapseXmlWhitespace (sRaw);
    final Pattern aPattern = switch (eType)
    {
      case DATE -> PATTERN_DATE;
      case DATE_TIME -> PATTERN_DATE_TIME;
      case TIME -> PATTERN_TIME;
      case G_YEAR -> PATTERN_G_YEAR;
      case G_YEAR_MONTH -> PATTERN_G_YEAR_MONTH;
    };
    final Matcher m = aPattern.matcher (s);
    if (!m.matches ())
      return null;
    try
    {
      final Value ret = switch (eType)
      {
        case DATE -> new Value (eType, LocalDateTime.of (_int (m, 1), _int (m, 2), _int (m, 3), 0, 0), "", _group (m, 4));
        case DATE_TIME -> new Value (eType,
                                     LocalDateTime.of (_int (m, 1), _int (m, 2), _int (m, 3), _int (m, 4), _int (m, 5), _int (m, 6)),
                                     _group (m, 7),
                                     _group (m, 8));
        case TIME -> new Value (eType,
                                LocalDateTime.of (2000, 1, 1, _int (m, 1), _int (m, 2), _int (m, 3)),
                                _group (m, 4),
                                _group (m, 5));
        case G_YEAR -> new Value (eType, LocalDateTime.of (_int (m, 1), 1, 1, 0, 0), "", _group (m, 2));
        case G_YEAR_MONTH -> new Value (eType, LocalDateTime.of (_int (m, 1), _int (m, 2), 1, 0, 0), "", _group (m, 3));
      };
      return ret.base ().getYear () >= 1 && _isValidTz (ret.tz ()) ? ret : null;
    }
    catch (final DateTimeException ex)
    {
      // Impossible date or time
      return null;
    }
  }

  @NonNull
  private static String _format (@NonNull final Value aValue)
  {
    final LocalDateTime b = aValue.base ();
    final String sDate = StringHelper.getLeadingZero (b.getYear (), 4) +
                         "-" +
                         StringHelper.getLeadingZero (b.getMonthValue (), 2) +
                         "-" +
                         StringHelper.getLeadingZero (b.getDayOfMonth (), 2);
    final String sTime = StringHelper.getLeadingZero (b.getHour (), 2) +
                         ":" +
                         StringHelper.getLeadingZero (b.getMinute (), 2) +
                         ":" +
                         StringHelper.getLeadingZero (b.getSecond (), 2) +
                         aValue.fraction ();
    final String sMain = switch (aValue.type ())
    {
      case DATE -> sDate;
      case DATE_TIME -> sDate + "T" + sTime;
      case TIME -> sTime;
      case G_YEAR -> StringHelper.getLeadingZero (b.getYear (), 4);
      case G_YEAR_MONTH -> StringHelper.getLeadingZero (b.getYear (), 4) + "-" + StringHelper.getLeadingZero (b.getMonthValue (), 2);
    };
    return sMain + aValue.tz ();
  }

  /**
   * @return The value moved by the given number of units of the type (days, seconds, years or
   *         months), or <code>null</code> if a time would leave its day.
   */
  @Nullable
  private static Value _step (@NonNull final Value aValue, final long nUnits)
  {
    final LocalDateTime b = aValue.base ();
    final LocalDateTime aNew = switch (aValue.type ())
    {
      case DATE -> b.plusDays (nUnits);
      case DATE_TIME, TIME -> b.plusSeconds (nUnits);
      case G_YEAR -> b.plusYears (nUnits);
      case G_YEAR_MONTH -> b.plusMonths (nUnits);
    };
    if (aValue.type () == EType.TIME && !aNew.toLocalDate ().equals (b.toLocalDate ()))
      return null;
    if (aNew.getYear () < 1 || aNew.getYear () > 9999)
      return null;
    return aValue.with (aNew);
  }

  @Nullable
  private static Limit _getLimit (@NonNull final IMutationContext aCtx,
                                  @NonNull final EType eType,
                                  @NonNull final String sKey,
                                  final boolean bLower,
                                  final boolean bInclusive,
                                  @Nullable final String sSchemaValue)
  {
    final boolean bParam = aCtx.getParameters ().has (sKey);
    final String sValue = bParam ? aCtx.getParameters ().getFirst (sKey) : sSchemaValue;
    if (sValue == null)
    {
      if (bParam)
        aCtx.error ("The key '" + sKey + "' requires a value");
      return null;
    }
    final Value aValue = _parse (eType, sValue);
    if (aValue == null)
    {
      if (bParam)
        aCtx.error ("Invalid value '" + sValue + "' of key '" + sKey + "'. A computable " + eType.getName () + " is required");
      else
        aCtx.warn ("The schema facet '" + sKey + "' with the value '" + sValue + "' cannot be used");
      return null;
    }
    return new Limit (sKey, aValue, bLower, bInclusive);
  }

  private static void _addBoundary (@NonNull final ICommonsList <NewValue> aValues, @NonNull final ICommonsList <Limit> aLimits)
  {
    for (final Limit aLimit : aLimits)
    {
      // The value beyond an inclusive limit, the value inside an exclusive limit
      final boolean bDown = aLimit.lower () == aLimit.inclusive ();
      final Value aNext = _step (aLimit.value (), bDown ? -1 : 1);
      aValues.add (new NewValue (aLimit.key (), _format (aLimit.value ()), !aLimit.inclusive ()));
      if (aNext != null)
        aValues.add (new NewValue ((bDown ? "below " : "above ") + aLimit.key (), _format (aNext), aLimit.inclusive ()));
    }
  }

  private static void _addLexical (@NonNull final ICommonsList <NewValue> aValues, @NonNull final Value aValue)
  {
    // The same instant with other timezone spellings
    if ("Z".equals (aValue.tz ()))
      aValues.add (new NewValue ("timezone +00:00", _format (aValue.withTz ("+00:00"))));
    else
      if ("+00:00".equals (aValue.tz ()) || "-00:00".equals (aValue.tz ()))
        aValues.add (new NewValue ("timezone Z", _format (aValue.withTz ("Z"))));
    if (aValue.type () == EType.DATE_TIME || aValue.type () == EType.TIME)
    {
      if (aValue.fraction ().isEmpty ())
      {
        aValues.add (new NewValue ("fraction .0", _format (aValue.withFraction (".0"))));
        aValues.add (new NewValue ("fraction .000", _format (aValue.withFraction (".000"))));
      }
      else
        aValues.add (new NewValue ("fraction with trailing zeros", _format (aValue.withFraction (aValue.fraction () + "00"))));
    }
    // Midnight of a day is 24:00:00 of the previous day
    if (aValue.type () == EType.DATE_TIME &&
        aValue.fraction ().isEmpty () &&
        aValue.base ().toLocalTime ().toSecondOfDay () == 0 &&
        aValue.base ().minusDays (1).getYear () >= 1)
    {
      final Value aPrev = aValue.with (aValue.base ().minusDays (1));
      final String sPrev = _format (aPrev);
      aValues.add (new NewValue ("24:00:00 of the previous day", sPrev.substring (0, 11) + "24:00:00" + aValue.tz ()));
    }
  }

  private static void _addTimezone (@NonNull final ICommonsList <NewValue> aValues,
                                    @NonNull final Value aValue,
                                    @Nullable final String sExplicitTimezone)
  {
    if (aValue.tz ().isEmpty ())
    {
      final boolean bProhibited = TZ_PROHIBITED.equals (sExplicitTimezone);
      for (final String sTz : ADDED_TIMEZONES)
        aValues.add (new NewValue ("timezone " + sTz, _format (aValue.withTz (sTz)), bProhibited));
    }
    else
      aValues.add (new NewValue ("without timezone", _format (aValue.withTz ("")), TZ_REQUIRED.equals (sExplicitTimezone)));
  }

  @NonNull
  private static ICommonsList <String> _getInvalid (@NonNull final EType eType)
  {
    return switch (eType)
    {
      case DATE -> new CommonsArrayList <> ("2023-02-29",
                                            "2024-02-30",
                                            "2024-13-01",
                                            "2024-00-10",
                                            "2024-01-32",
                                            "2024-1-1",
                                            "24-01-01",
                                            "2024/01/01",
                                            "01.01.2024",
                                            "20240101",
                                            "2024-01-01T00:00:00",
                                            "2024-01-01+15:00",
                                            "2024-01-01+0100",
                                            "2024-W01-1",
                                            "+2024-01-01",
                                            "");
      case DATE_TIME -> new CommonsArrayList <> ("2024-01-01T25:00:00",
                                                 "2024-01-01T12:60:00",
                                                 "2024-01-01T12:00:60",
                                                 "2024-01-01T24:00:01",
                                                 "2024-02-30T12:00:00",
                                                 "2024-01-01 12:00:00",
                                                 "2024-01-01T12:00",
                                                 "2024-01-01T12:00:00+0100",
                                                 "2024-01-01T12:00:00+15:00",
                                                 "2024-01-01",
                                                 "20240101T120000",
                                                 "");
      case TIME -> new CommonsArrayList <> ("25:00:00",
                                            "12:60:00",
                                            "12:00:60",
                                            "24:00:01",
                                            "12:00",
                                            "1:00:00",
                                            "12.00.00",
                                            "12:00:00+0100",
                                            "12:00:00+15:00",
                                            "");
      case G_YEAR -> new CommonsArrayList <> ("24", "202", "2024-01", "ABCD", "2024.0", "+2024", "");
      case G_YEAR_MONTH -> new CommonsArrayList <> ("2024-13", "2024-00", "2024-1", "2024/01", "202401", "2024", "");
    };
  }

  private static void _addRelative (@NonNull final ICommonsList <NewValue> aValues, @NonNull final Value aValue)
  {
    switch (aValue.type ())
    {
      case DATE:
      {
        final LocalDateTime b = aValue.base ();
        aValues.add (new NewValue ("plus one day", _format (aValue.with (b.plusDays (1)))));
        aValues.add (new NewValue ("minus one day", _format (aValue.with (b.minusDays (1)))));
        aValues.add (new NewValue ("plus one month", _format (aValue.with (b.plusMonths (1)))));
        aValues.add (new NewValue ("plus one year", _format (aValue.with (b.plusYears (1)))));
        aValues.add (new NewValue ("end of month",
                                   _format (aValue.with (b.withDayOfMonth (YearMonth.from (b).lengthOfMonth ())))));
        int nLeapYear = b.getYear ();
        while (!Year.isLeap (nLeapYear))
          nLeapYear++;
        aValues.add (new NewValue ("leap day", _format (aValue.with (LocalDateTime.of (nLeapYear, 2, 29, 0, 0)))));
        break;
      }
      case DATE_TIME:
      {
        final LocalDateTime b = aValue.base ();
        aValues.add (new NewValue ("plus one second", _format (aValue.with (b.plusSeconds (1)))));
        aValues.add (new NewValue ("minus one second", _format (aValue.with (b.minusSeconds (1)))));
        aValues.add (new NewValue ("plus one day", _format (aValue.with (b.plusDays (1)))));
        aValues.add (new NewValue ("midnight", _format (aValue.with (b.toLocalDate ().atStartOfDay ()).withFraction (""))));
        break;
      }
      case TIME:
      {
        final LocalDateTime b = aValue.base ();
        aValues.add (new NewValue ("plus one second", _format (aValue.with (b.plusSeconds (1).withYear (2000).withDayOfYear (1)))));
        aValues.add (new NewValue ("minus one second", _format (aValue.with (b.minusSeconds (1).withYear (2000).withDayOfYear (1)))));
        aValues.add (new NewValue ("midnight", _format (aValue.with (b.toLocalDate ().atStartOfDay ()).withFraction (""))));
        aValues.add (new NewValue ("last second", _format (aValue.with (b.withHour (23).withMinute (59).withSecond (59)).withFraction (""))));
        break;
      }
      case G_YEAR:
        aValues.add (new NewValue ("plus one year", _format (aValue.with (aValue.base ().plusYears (1)))));
        aValues.add (new NewValue ("minus one year", _format (aValue.with (aValue.base ().minusYears (1)))));
        break;
      case G_YEAR_MONTH:
        aValues.add (new NewValue ("plus one month", _format (aValue.with (aValue.base ().plusMonths (1)))));
        aValues.add (new NewValue ("minus one month", _format (aValue.with (aValue.base ().minusMonths (1)))));
        break;
    }
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final boolean bExplicitModes = aCtx.getParameters ().has (PARAM_MODE);
    final ICommonsList <String> aModes = getKeywords (aCtx, PARAM_MODE, ALL_MODES, ALL_MODES);
    if (aModes == null)
      return null;

    // The type: parameter, schema, or guessed from the current value
    EType eType = null;
    boolean bTypeStated = false;
    if (aCtx.getParameters ().has (PARAM_TYPE))
    {
      final String sType = aCtx.getParameters ().getFirst (PARAM_TYPE);
      eType = _getTypeOfName (sType);
      if (eType == null)
      {
        aCtx.error ("Invalid value '" + sType + "' of key '" + PARAM_TYPE + "'. Allowed are date, dateTime, time, gYear and gYearMonth");
        return null;
      }
      bTypeStated = true;
    }
    SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
    if (aSchema != null)
    {
      final EType eSchemaType = _getTypeOfName (aSchema.builtinType ());
      if (eSchemaType == null)
      {
        aCtx.warn ("The schema type '" + aSchema.typeName () + "' of " + aTarget.getDisplayName () +
                   " is no supported date or time type (it is based on 'xs:" + aSchema.builtinType () + "'), so its facets are not used");
        aSchema = null;
      }
      else
        if (eType == null)
        {
          eType = eSchemaType;
          bTypeStated = true;
        }
    }
    if (eType == null)
      for (final EType e : new EType [] { EType.DATE_TIME, EType.DATE, EType.TIME, EType.G_YEAR_MONTH, EType.G_YEAR })
        if (_parse (e, sCurrentValue) != null)
        {
          eType = e;
          break;
        }
    if (eType == null)
    {
      aCtx.error ("The key '" + PARAM_TYPE + "' or a schema type is required, because the type cannot be guessed from the current value '" +
                  getDisplayValue (sCurrentValue) + "'");
      return null;
    }

    // The limits: a side with a parameter does not use the schema
    final boolean bLowerParam = aCtx.getParameters ().has (PARAM_MIN_INCLUSIVE) || aCtx.getParameters ().has (PARAM_MIN_EXCLUSIVE);
    final boolean bUpperParam = aCtx.getParameters ().has (PARAM_MAX_INCLUSIVE) || aCtx.getParameters ().has (PARAM_MAX_EXCLUSIVE);
    final SchemaTypeInfo aLowerSchema = bLowerParam ? null : aSchema;
    final SchemaTypeInfo aUpperSchema = bUpperParam ? null : aSchema;
    final ICommonsList <Limit> aLimits = new CommonsArrayList <> ();
    final String [] aKeys = { PARAM_MIN_INCLUSIVE, PARAM_MIN_EXCLUSIVE, PARAM_MAX_INCLUSIVE, PARAM_MAX_EXCLUSIVE };
    for (final String sKey : aKeys)
    {
      final boolean bLower = sKey.startsWith ("min");
      final boolean bInclusive = sKey.endsWith ("inclusive");
      final SchemaTypeInfo aSide = bLower ? aLowerSchema : aUpperSchema;
      final String sSchemaValue = aSide == null ? null : switch (sKey)
      {
        case PARAM_MIN_INCLUSIVE -> aSide.minInclusive ();
        case PARAM_MIN_EXCLUSIVE -> aSide.minExclusive ();
        case PARAM_MAX_INCLUSIVE -> aSide.maxInclusive ();
        default -> aSide.maxExclusive ();
      };
      final Limit aLimit = _getLimit (aCtx, eType, sKey, bLower, bInclusive, sSchemaValue);
      if (aLimit != null)
        aLimits.add (aLimit);
      else
        if (aCtx.getParameters ().has (sKey))
          return null;
    }

    if (aLimits.isEmpty ())
    {
      if (bExplicitModes && aModes.contains (MODE_BOUNDARY))
      {
        aCtx.error ("The mode '" + MODE_BOUNDARY + "' requires a limit (parameter or schema facet)");
        return null;
      }
      aModes.remove (MODE_BOUNDARY);
    }

    final Value aValue = _parse (eType, sCurrentValue);
    // The explicitTimezone facet: parameter, else schema
    String sExplicitTimezone = null;
    if (aCtx.getParameters ().has (PARAM_EXPLICIT_TIMEZONE))
    {
      sExplicitTimezone = aCtx.getParameters ().getFirst (PARAM_EXPLICIT_TIMEZONE);
      if (!TZ_REQUIRED.equals (sExplicitTimezone) && !TZ_PROHIBITED.equals (sExplicitTimezone) && !TZ_OPTIONAL.equals (sExplicitTimezone))
      {
        aCtx.error ("Invalid value '" + sExplicitTimezone + "' of key '" + PARAM_EXPLICIT_TIMEZONE + "'. Allowed are '" + TZ_REQUIRED +
                    "', '" + TZ_PROHIBITED + "' and '" + TZ_OPTIONAL + "'");
        return null;
      }
    }
    else
      if (aSchema != null)
        sExplicitTimezone = aSchema.explicitTimezone ();

    if (aValue == null && (aModes.contains (MODE_LEXICAL) || aModes.contains (MODE_RELATIVE) || aModes.contains (MODE_TIMEZONE)))
    {
      aCtx.error ("The current value '" + getDisplayValue (sCurrentValue) + "' of " + aTarget.getDisplayName () +
                  " is not a computable " + eType.getName () + ". Only the modes '" + MODE_BOUNDARY + "' and '" + MODE_INVALID + "' can be used");
      return null;
    }

    final ICommonsList <NewValue> aAll = new CommonsArrayList <> ();
    for (final String sMode : aModes)
      switch (sMode)
      {
        case MODE_BOUNDARY -> _addBoundary (aAll, aLimits);
        case MODE_LEXICAL -> _addLexical (aAll, aValue);
        case MODE_TIMEZONE -> _addTimezone (aAll, aValue, sExplicitTimezone);
        case MODE_INVALID -> {
          for (final String sInvalid : _getInvalid (eType))
            aAll.add (new NewValue ("invalid '" + sInvalid + "'", sInvalid, bTypeStated));
        }
        case MODE_RELATIVE -> _addRelative (aAll, aValue);
        default -> throw new IllegalStateException ("Unexpected mode '" + sMode + "'");
      }

    // The first variant of a value is kept; it is known to be invalid if any variant of the value is
    final ICommonsMap <String, Integer> aSeen = new CommonsHashMap <> ();
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final NewValue aNewValue : aAll)
      if (!aNewValue.value ().equals (sCurrentValue))
      {
        final Integer aIndex = aSeen.get (aNewValue.value ());
        if (aIndex == null)
        {
          aSeen.put (aNewValue.value (), Integer.valueOf (ret.size ()));
          ret.add (aNewValue);
        }
        else
          if (aNewValue.knownInvalid ())
          {
            final NewValue aFirst = ret.get (aIndex.intValue ());
            ret.set (aIndex.intValue (), new NewValue (aFirst.name (), aFirst.value (), true));
          }
      }
    return ret;
  }
}
