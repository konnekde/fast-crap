/*
 * The MIT License (MIT)
 *
 * Copyright (c) 2014 by Bart Kiers (original author) and Alexandre Vitorelli (contributor -> ported to CSharp)
 * Copyright (c) 2017-2020 by Ivan Kochurkin (Positive Technologies):
    added ECMAScript 6 support, cleared and transformed to the universal grammar.
 * Copyright (c) 2018 by Juan Alvarez (contributor -> ported to Go)
 * Copyright (c) 2019 by Student Main (contributor -> ES2020)
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

// $antlr-format alignTrailingComments true, columnLimit 150, minEmptyLines 1, maxEmptyLinesToKeep 1, reflowComments false, useTab false
// $antlr-format allowShortRulesOnASingleLine false, allowShortBlocksOnASingleLine true, alignSemicolons hanging, alignColons hanging

parser grammar TypeScriptParser;

// Insert here @header for C++ parser.

options {
    tokenVocab = TypeScriptLexer;
    superClass = TypeScriptParserBase;
}

program
    : HashBangLine? sourceElements? EOF
    ;

sourceElement
    : statement
    ;

statement
    : block
    | declareStatement
    | interfaceDeclaration
    | typeAliasDeclaration
    | enumDeclaration
    | namespaceDeclaration
    | variableStatement
    | importStatement
    | exportStatement
    | emptyStatement_
    | classDeclaration
    | functionDeclaration
    | expressionStatement
    | ifStatement
    | iterationStatement
    | continueStatement
    | breakStatement
    | returnStatement
    | yieldStatement
    | withStatement
    | labelledStatement
    | switchStatement
    | throwStatement
    | tryStatement
    | debuggerStatement
    ;

block
    : '{' statementList? '}'
    ;

statementList
    : statement+
    ;

importStatement
    : Import ({this.typeImportAhead()}? Identifier)? importFromBlock
    | Import identifier '=' (identifier '(' StringLiteral ')' | entityName) eos
    ;

importFromBlock
    : importDefault? (importNamespace | importModuleItems) importFrom eos
    | StringLiteral eos
    ;

importModuleItems
    : '{' (importAliasName ',')* (importAliasName ','?)? '}'
    ;

importAliasName
    : ({this.typeModifierAhead()}? Identifier)? moduleExportName (As importedBinding)?
    ;

moduleExportName
    : identifierName
    | StringLiteral
    ;

// yield and await are permitted as BindingIdentifier in the grammar
importedBinding
    : Identifier
    | Yield
    | Await
    ;

importDefault
    : aliasName ','
    ;

importNamespace
    : ('*' | identifierName) (As identifierName)?
    ;

importFrom
    : From StringLiteral (With objectLiteral)?
    ;

aliasName
    : identifierName (As identifierName)?
    ;

exportStatement
    : decorator* Export Default? (({this.typeExportAhead()}? Identifier)? exportFromBlock | declaration) eos # ExportDeclaration
    | decorator* Export Default singleExpression eos                 # ExportDefaultDeclaration
    | Export '=' singleExpression eos                     # ExportAssignment
    | Export As {this.n("namespace")}? Identifier identifier eos # ExportAsNamespace
    ;

exportFromBlock
    : importNamespace importFrom eos
    | exportModuleItems importFrom? eos
    ;

exportModuleItems
    : '{' (exportAliasName ',')* (exportAliasName ','?)? '}'
    ;

exportAliasName
    : ({this.typeModifierAhead()}? Identifier)? moduleExportName (As moduleExportName)?
    ;

declaration
    : declareStatement
    | interfaceDeclaration
    | typeAliasDeclaration
    | enumDeclaration
    | namespaceDeclaration
    | variableStatement
    | classDeclaration
    | functionDeclaration
    ;

variableStatement
    : variableDeclarationList eos
    ;

variableDeclarationList
    : varModifier variableDeclaration (',' variableDeclaration)*
    ;

singleVariableDeclaration
    : varModifier variableDeclaration
    ;

variableDeclaration
    : assignable '!'? typeAnnotation? ('=' singleExpression)? // ECMAScript 6: Array & Object Matching
    ;

emptyStatement_
    : SemiColon
    ;

expressionStatement
    : {this.notOpenBraceAndNotFunction()}? expressionSequence eos
    ;

ifStatement
    : If '(' expressionSequence ')' statement (Else statement)?
    ;

iterationStatement
    : Do statement While '(' expressionSequence ')' eos                                                                     # DoStatement
    | While '(' expressionSequence ')' statement                                                                            # WhileStatement
    | For '(' (expressionSequence | variableDeclarationList)? ';' expressionSequence? ';' expressionSequence? ')' statement # ForStatement
    | For '(' (singleExpression | singleVariableDeclaration) In expressionSequence ')' statement                            # ForInStatement
    | For Await? '(' (singleExpression | singleVariableDeclaration) Of expressionSequence ')' statement                     # ForOfStatement
    ;

varModifier // let, const - ECMAScript 6
    : Var
    | let_
    | Const
    | {this.keywordBeforeName("using")}? Identifier
    | {this.awaitUsingAhead()}? Await Identifier
    ;

continueStatement
    : Continue ({this.notLineTerminator()}? identifier)? eos
    ;

breakStatement
    : Break ({this.notLineTerminator()}? identifier)? eos
    ;

returnStatement
    : Return ({this.notLineTerminator()}? expressionSequence)? eos
    ;

yieldStatement
    : (Yield | YieldStar) ({this.notLineTerminator()}? expressionSequence)? eos
    ;

withStatement
    : With '(' expressionSequence ')' statement
    ;

switchStatement
    : Switch '(' expressionSequence ')' caseBlock
    ;

caseBlock
    : '{' caseClauses? (defaultClause caseClauses?)? '}'
    ;

caseClauses
    : caseClause+
    ;

caseClause
    : Case expressionSequence ':' statementList?
    ;

defaultClause
    : Default ':' statementList?
    ;

labelledStatement
    : identifier ':' statement
    ;

throwStatement
    : Throw {this.notLineTerminator()}? expressionSequence eos
    ;

tryStatement
    : Try block (catchProduction finallyProduction? | finallyProduction)
    ;

catchProduction
    : Catch ('(' (assignable typeAnnotation?)? ')')? block
    ;

finallyProduction
    : Finally block
    ;

debuggerStatement
    : Debugger eos
    ;

functionDeclaration
    : Async? Function_ '*'? identifier typeParameters? '(' formalParameterList? ')' returnType? (functionBody | eos)
    ;

interfaceDeclaration
    : {this.keywordBeforeName("interface")}? Identifier identifier typeParameters? (Extends typeReference (',' typeReference)*)? objectType
    ;

objectType
    : '{' typeMember* '}'
    ;

typeMember
    : typeMemberBody (';' | ',')?
    ;

typeMemberBody
    : typeParameters? '(' formalParameterList? ')' returnType?
    | New typeParameters? '(' formalParameterList? ')' returnType?
    | {this.indexSignatureAhead()}? readonlyModifier? '[' identifier ':' type_ ']' typeAnnotation
    | {this.accessorAhead("get")}? Identifier propertyName '(' ')' returnType?
    | {this.accessorAhead("set")}? Identifier propertyName '(' formalParameterList? ')'
    | readonlyModifier? propertyName '?'? (typeParameters? '(' formalParameterList? ')' returnType? | typeAnnotation?)
    ;

lessThan
    : LessThan
    | TypeOpen
    | InstantiationOpen
    ;

typeParameters
    : lessThan typeParameter (',' typeParameter)* ','? '>'
    ;

typeParameter
    : typeParameterModifier* identifier (Extends type_)? ('=' type_)?
    ;

parameterModifier
    : Public
    | Private
    | Protected
    | Readonly
    | Override
    ;

typeParameterModifier
    : Const
    | In
    | {this.keywordBeforeName("out")}? Identifier
    ;

declareStatement
    : {this.declareAhead()}? Identifier (variableStatement | functionDeclaration | classDeclaration | interfaceDeclaration
        | typeAliasDeclaration | enumDeclaration | namespaceDeclaration | globalDeclaration)
    ;

globalDeclaration
    : {this.n("global")}? Identifier '{' sourceElements? '}'
    ;

enumDeclaration
    : Const? Enum identifier '{' (enumMember (',' enumMember)* ','?)? '}'
    ;

enumMember
    : propertyName ('=' singleExpression)?
    ;

namespaceDeclaration
    : ({this.keywordBeforeName("namespace")}? | {this.keywordBeforeName("module")}?) Identifier identifier ('.' identifierName)* '{' sourceElements? '}'
    | {this.moduleOfStringAhead()}? Identifier StringLiteral ('{' sourceElements? '}' | eos)
    ;

typeAliasDeclaration
    : {this.keywordBeforeName("type")}? Identifier identifier typeParameters? '=' type_ eos
    ;

typeAnnotation
    : ':' type_
    ;

returnType
    : ':' typeOrPredicate
    ;

typeOrPredicate
    : typePredicate
    | type_
    ;

typePredicate
    : {this.assertsAhead()}? Identifier (This | identifier) ({this.n("is")}? Identifier type_)?
    | {this.predicateAhead()}? (This | identifier) Identifier type_
    ;

type_
    : functionType
    | constructorType
    | conditionalType
    ;

conditionalType
    : unionType ({this.notLineTerminator()}? Extends nonConditionalType '?' type_ ':' type_)?
    ;

nonConditionalType
    : functionType
    | constructorType
    | unionType
    ;

functionType
    : typeParameters? '(' formalParameterList? ')' '=>' typeOrPredicate
    ;

constructorType
    : ({this.n("abstract")}? Identifier)? New typeParameters? '(' formalParameterList? ')' '=>' type_
    ;

unionType
    : '|'? intersectionType ('|' intersectionType)*
    ;

intersectionType
    : '&'? typeOperator ('&' typeOperator)*
    ;

typeOperator
    : {this.typeOperatorAhead("keyof")}? Identifier typeOperator
    | {this.typeOperatorAhead("unique")}? Identifier typeOperator
    | {this.typeOperatorAhead("readonly")}? Readonly typeOperator
    | {this.typeOperatorAhead("infer")}? Identifier identifier (Extends nonConditionalType)?
    | postfixType
    ;

postfixType
    : primaryType ({this.notLineTerminator()}? '[' type_? ']')*
    ;

primaryType
    : '(' type_ ')'
    | typeQuery
    | importType
    | typeReference
    | literalType
    | {this.mappedTypeAhead()}? mappedType
    | objectType
    | tupleType
    | templateLiteralType
    | This
    | Void
    | NullLiteral
    ;

mappedType
    : '{' ('+' | '-')? readonlyModifier? '[' identifier In type_ (As type_)? ']' ('+' | '-')? '?'? typeAnnotation? (';' | ',')? '}'
    ;

readonlyModifier
    : {this.memberModifierAhead("readonly")}? Readonly
    ;

templateLiteralType
    : BackTick (TemplateStringAtom | TemplateStringStartExpression type_ TemplateCloseBrace)* BackTick
    ;

typeQuery
    : Typeof (importType | This ('.' identifierName)* | entityName typeArguments?)
    ;

importType
    : Import '(' StringLiteral ')' ('.' entityName)? typeArguments?
    ;

typeReference
    : entityName typeArguments?
    ;

entityName
    : identifier ('.' identifierName)*
    ;

literalType
    : '-'? numericLiteral
    | '-'? bigintLiteral
    | StringLiteral
    | BooleanLiteral
    ;

tupleType
    : '[' (tupleElement (',' tupleElement)* ','?)? ']'
    ;

tupleElement
    : {this.labeledTupleElementAhead()}? Ellipsis? identifierName '?'? ':' type_
    | Ellipsis? type_ '?'?
    ;

typeArguments
    : lessThan typeArgumentList
    ;

typeArgumentList
    : type_ (',' type_)* ','? '>'
    ;

classDeclaration
    : decorator* ({this.abstractClassAhead()}? Identifier)? Class identifier typeParameters? classTail
    ;

decorator
    : '@' (identifierName ('.' identifierName)* arguments? | '(' singleExpression ')')
    ;

classTail
    : (Extends heritageExpression typeArguments?)? ({this.n("implements")}? Identifier typeReference (',' typeReference)*)?
      '{' classElement* '}'
    ;

heritageExpression
    : heritageExpression '.' identifierName
    | heritageExpression arguments
    | '(' singleExpression ')'
    | identifier
    ;

classElement
    : decorator* classMember
    | emptyStatement_
    ;

classMember
    : memberModifier* methodDefinition
    | memberModifier* fieldDefinition
    | memberModifier* {this.indexSignatureAhead()}? '[' identifier ':' type_ ']' typeAnnotation
    | {this.n("static")}? Identifier block
    ;

memberModifier
    : {this.classModifierAhead()}? (Identifier | Public | Private | Protected | Readonly | Override)
    ;

methodDefinition
    : (Async {this.notLineTerminator()}?)? '*'? classElementName '?'? typeParameters? '(' formalParameterList? ')' returnType? (functionBody | eos)
    | '*'? getter '(' ')' returnType? (functionBody | eos)
    | '*'? setter '(' formalParameterList? ')' (functionBody | eos)
    ;

fieldDefinition
    : classElementName ('?' | '!')? typeAnnotation? initializer?
    ;

classElementName
    : propertyName
    | privateIdentifier
    ;

privateIdentifier
    : '#' identifierName
    ;

formalParameterList
    : formalParameterArg (',' formalParameterArg)* (',' lastFormalParameterArg | ',')?
    | lastFormalParameterArg
    ;

formalParameterArg
    : decorator* parameterModifier* assignable '?'? typeAnnotation? ('=' singleExpression)? // ECMAScript 6: Initialization
    ;

lastFormalParameterArg // ECMAScript 6: Rest Parameter
    : Ellipsis assignable typeAnnotation?
    ;

functionBody
    : '{' sourceElements? '}'
    ;

sourceElements
    : sourceElement+
    ;

arrayLiteral
    : ('[' elementList ']')
    ;

// JavaScript supports arrasys like [,,1,2,,].
elementList
    : ','* arrayElement? (','+ arrayElement) * ','* // Yes, everything is optional
    ;

arrayElement
    : Ellipsis? singleExpression
    ;

propertyAssignment
    : propertyName ':' singleExpression                                  # PropertyExpressionAssignment
    | '[' singleExpression ']' ':' singleExpression                      # ComputedPropertyExpressionAssignment
    | Async? '*'? propertyName typeParameters? '(' formalParameterList? ')' returnType? functionBody # FunctionProperty
    | getter '(' ')' returnType? functionBody                            # PropertyGetter
    | setter '(' formalParameterArg ')' functionBody                     # PropertySetter
    | Ellipsis? singleExpression                                         # PropertyShorthand
    ;

propertyName
    : identifierName
    | StringLiteral
    | numericLiteral
    | '[' singleExpression ']'
    ;

arguments
    : '(' (argument (',' argument)* ','?)? ')'
    ;

argument
    : Ellipsis? (singleExpression | identifier)
    ;

expressionSequence
    : singleExpression (',' singleExpression)*
    ;

singleExpression
    : anonymousFunction                                                    # FunctionExpression
    | Class identifier? typeParameters? classTail                          # ClassExpression
    | singleExpression '?.'? '[' expressionSequence ']'                    # MemberIndexExpression
    | singleExpression ('?.' | '.') '#'? identifierName                    # MemberDotExpression
    // Split to try `new Date()` first, then `new Date`.
    | New identifier (TypeOpen typeArgumentList)? arguments # NewExpression
    | New singleExpression                                                 # NewExpression
    | singleExpression '?.'? arguments                                     # ArgumentsExpression
    | singleExpression '?.'? TypeOpen typeArgumentList arguments # ArgumentsExpression
    | singleExpression InstantiationOpen typeArgumentList                  # InstantiationExpression
    | New '.' identifier                                                   # MetaExpression // new.target
    | singleExpression {this.notLineTerminator()}? '++'                    # PostIncrementExpression
    | singleExpression {this.notLineTerminator()}? '--'                    # PostDecreaseExpression
    | singleExpression {this.notLineTerminator()}? '!'                     # NonNullExpression
    | Delete singleExpression                                              # DeleteExpression
    | Void singleExpression                                                # VoidExpression
    | Typeof singleExpression                                              # TypeofExpression
    | '++' singleExpression                                                # PreIncrementExpression
    | '--' singleExpression                                                # PreDecreaseExpression
    | '+' singleExpression                                                 # UnaryPlusExpression
    | '-' singleExpression                                                 # UnaryMinusExpression
    | '~' singleExpression                                                 # BitNotExpression
    | '!' singleExpression                                                 # NotExpression
    | lessThan type_ '>' singleExpression                                 # TypeAssertionExpression
    | Await singleExpression                                               # AwaitExpression
    | <assoc = right> singleExpression '**' singleExpression               # PowerExpression
    | singleExpression ('*' | '/' | '%') singleExpression                  # MultiplicativeExpression
    | singleExpression ('+' | '-') singleExpression                        # AdditiveExpression
    | singleExpression '??' singleExpression                               # CoalesceExpression
    | singleExpression ('<<' | rightShift) singleExpression               # BitShiftExpression
    | singleExpression ('<' | '>' | '<=' | '>=') singleExpression          # RelationalExpression
    | singleExpression {this.notLineTerminator()}? As (Const | type_)      # AsExpression
    | singleExpression {this.notLineTerminator()}? Satisfies type_             # SatisfiesExpression
    | singleExpression Instanceof singleExpression                         # InstanceofExpression
    | singleExpression In singleExpression                                 # InExpression
    | singleExpression ('==' | '!=' | '===' | '!==') singleExpression      # EqualityExpression
    | singleExpression '&' singleExpression                                # BitAndExpression
    | singleExpression '^' singleExpression                                # BitXOrExpression
    | singleExpression '|' singleExpression                                # BitOrExpression
    | singleExpression '&&' singleExpression                               # LogicalAndExpression
    | singleExpression '||' singleExpression                               # LogicalOrExpression
    | singleExpression '?' singleExpression ':' singleExpression           # TernaryExpression
    | <assoc = right> singleExpression '=' singleExpression                # AssignmentExpression
    | <assoc = right> singleExpression assignmentOperator singleExpression # AssignmentOperatorExpression
    | Import '(' singleExpression ')'                                      # ImportExpression
    | Import '.' identifier                                                # ImportMetaExpression
    | singleExpression templateStringLiteral                               # TemplateStringExpression // ECMAScript 6
    | yieldStatement                                                       # YieldExpression          // ECMAScript 6
    | jsxElement                                                           # JsxExpression
    | This                                                                 # ThisExpression
    | identifier                                                           # IdentifierExpression
    | Super                                                                # SuperExpression
    | literal                                                              # LiteralExpression
    | arrayLiteral                                                         # ArrayLiteralExpression
    | objectLiteral                                                        # ObjectLiteralExpression
    | '(' expressionSequence ')'                                           # ParenthesizedExpression
    ;

rightShift
    : {this.adjacentMoreThans(2)}? '>' '>'
    | {this.adjacentMoreThans(3)}? '>' '>' '>'
    ;

jsxElement
    : JsxOpen JsxName JsxTypeArguments? jsxAttribute* JsxSelfClose
    | JsxOpen JsxName? JsxTypeArguments? jsxAttribute* JsxClose jsxChild* JsxClosingTagOpen JsxName? JsxClose
    ;

jsxAttribute
    : JsxName (JsxEquals jsxAttributeValue)?
    | JsxOpenBrace Ellipsis singleExpression JsxCloseBrace
    ;

jsxAttributeValue
    : JsxString
    | JsxOpenBrace singleExpression JsxCloseBrace
    ;

jsxChild
    : JsxText
    | jsxElement
    | JsxOpenBrace Ellipsis? singleExpression? JsxCloseBrace
    ;

initializer
    // TODO: must be `= AssignmentExpression` and we have such label alredy but it doesn't respect the specification.
    //  See https://tc39.es/ecma262/multipage/ecmascript-language-expressions.html#prod-Initializer
    : '=' singleExpression
    ;

assignable
    : identifier
    | keyword
    | arrayLiteral
    | objectLiteral
    ;

objectLiteral
    : '{' (propertyAssignment (',' propertyAssignment)* ','?)? '}'
    ;

anonymousFunction
    : functionDeclaration                                             # NamedFunction
    | Async? Function_ '*'? typeParameters? '(' formalParameterList? ')' returnType? functionBody # AnonymousFunctionDecl
    | Async? typeParameters? arrowFunctionParameters returnType? '=>' arrowFunctionBody # ArrowFunction
    ;

arrowFunctionParameters
    : propertyName
    | '(' formalParameterList? ')'
    ;

arrowFunctionBody
    : singleExpression
    | functionBody
    ;

assignmentOperator
    : '*='
    | '/='
    | '%='
    | '+='
    | '-='
    | '<<='
    | '>>='
    | '>>>='
    | '&='
    | '^='
    | '|='
    | '**='
    | '??='
    | '&&='
    | '||='
    ;

literal
    : NullLiteral
    | BooleanLiteral
    | StringLiteral
    | templateStringLiteral
    | RegularExpressionLiteral
    | numericLiteral
    | bigintLiteral
    ;

templateStringLiteral
    : BackTick templateStringAtom* BackTick
    ;

templateStringAtom
    : TemplateStringAtom
    | TemplateStringStartExpression singleExpression TemplateCloseBrace
    ;

numericLiteral
    : DecimalLiteral
    | HexIntegerLiteral
    | OctalIntegerLiteral
    | OctalIntegerLiteral2
    | BinaryIntegerLiteral
    ;

bigintLiteral
    : BigDecimalIntegerLiteral
    | BigHexIntegerLiteral
    | BigOctalIntegerLiteral
    | BigBinaryIntegerLiteral
    ;

getter
    : {this.n("get")}? identifier classElementName
    ;

setter
    : {this.n("set")}? identifier classElementName
    ;

identifierName
    : identifier
    | reservedWord
    ;

identifier
    : Identifier
    | Async
    | As
    | From
    | Yield
    | Of
    | Satisfies
    | Public
    | Private
    | Protected
    | Readonly
    | Override
    ;

reservedWord
    : keyword
    | NullLiteral
    | BooleanLiteral
    ;

keyword
    : Break
    | Do
    | Instanceof
    | Typeof
    | Case
    | Else
    | New
    | Var
    | Catch
    | Finally
    | Return
    | Void
    | Continue
    | For
    | Switch
    | While
    | Debugger
    | Function_
    | This
    | With
    | Default
    | If
    | Throw
    | Delete
    | In
    | Try
    | Class
    | Enum
    | Extends
    | Super
    | Const
    | Export
    | Import
    | let_
    | Yield
    | YieldStar
    | Async
    | Await
    | From
    | As
    | Of
    | Satisfies
    | Public
    | Private
    | Protected
    | Readonly
    | Override
    ;

let_
    : Let
    ;

eos
    : SemiColon
    | EOF
    | {this.lineTerminatorAhead()}?
    | {this.closeBrace()}?
    ;