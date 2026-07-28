import arc.graphics.*;
import arc.math.*;
import arc.struct.*;
import mindustry.content.*;
import mindustry.ctype.*;
import mindustry.game.*;
import mindustry.logic.*;
import mindustry.logic.LExecutor.*;
import mindustry.logic.LStatements.*;
import org.junit.jupiter.api.*;

import static mindustry.Vars.*;
import static org.junit.jupiter.api.Assertions.*;

/** Tests for the logic (processor) module: parsing, assembling and instruction execution. */
public class LogicTests{
    static final int maxSteps = 5000;

    @BeforeAll
    static void launchApplication(){
        ApplicationTests.launchApplication();
    }

    static LExecutor exec(String code){
        LExecutor exec = new LExecutor();
        exec.load(LAssembler.assemble(code, true));
        return exec;
    }

    /** Runs the executor until the counter passes the last instruction, or the step limit is hit. */
    static LExecutor run(String code){
        LExecutor exec = exec(code);
        int steps = 0;
        while(exec.counter.numval < exec.instructions.length){
            exec.runOnce();
            if(++steps > maxSteps) fail("Program did not terminate after " + maxSteps + " instructions.");
        }
        return exec;
    }

    static double num(LExecutor exec, String name){
        LVar var = exec.optionalVar(name);
        assertNotNull(var, "Variable " + name + " does not exist.");
        return var.num();
    }

    static Object obj(LExecutor exec, String name){
        LVar var = exec.optionalVar(name);
        assertNotNull(var, "Variable " + name + " does not exist.");
        return var.obj();
    }

    @Test
    void emptyProgram(){
        assertEquals(0, LAssembler.read("", false).size);
        assertEquals(0, LAssembler.read(null, false).size);
        assertFalse(new LExecutor().initialized());
    }

    @Test
    void setAndOp(){
        LExecutor exec = run("set x 5\nop add y x 3\nop mul z y 2");

        assertEquals(5, num(exec, "x"));
        assertEquals(8, num(exec, "y"));
        assertEquals(16, num(exec, "z"));
    }

    @Test
    void numberLiterals(){
        LExecutor exec = run("""
        set dec 3.5
        set neg -7
        set hex 0x1f
        set negHex -0x10
        set bin 0b1011
        set exp 1e3
        """);

        assertEquals(3.5, num(exec, "dec"));
        assertEquals(-7, num(exec, "neg"));
        assertEquals(31, num(exec, "hex"));
        assertEquals(-16, num(exec, "negHex"));
        assertEquals(11, num(exec, "bin"));
        assertEquals(1000, num(exec, "exp"));
    }

    @Test
    void colorLiterals(){
        LExecutor exec = run("set red %ff0000\nset half %ff000080\nset named %[white]");

        assertEquals(Color.toDoubleBits(255, 0, 0, 255), num(exec, "red"));
        assertEquals(Color.toDoubleBits(255, 0, 0, 128), num(exec, "half"));
        assertEquals(Color.white.toDoubleBits(), num(exec, "named"));
    }

    @Test
    void stringLiterals(){
        LExecutor exec = run("set s \"hello world\"\nset multi \"a\\nb\"");

        assertEquals("hello world", obj(exec, "s"));
        assertEquals("a\nb", obj(exec, "multi"));
    }

    @Test
    void constantsAreNotWritable(){
        LExecutor exec = run("set @pi 3\nop add out @pi 0");

        assertEquals(Mathf.PI, num(exec, "out"), 0.00001);
    }

    @Test
    void commentsAndSemicolons(){
        LExecutor exec = run("""
        #a leading comment
        set x 1 #trailing comment
        set y 2; set z 3
        """);

        assertEquals(1, num(exec, "x"));
        assertEquals(2, num(exec, "y"));
        assertEquals(3, num(exec, "z"));
    }

    @Test
    void invalidStatementsBecomeNoops(){
        Seq<LStatement> statements = LAssembler.read("this is not a real instruction\nset x 1", false);

        assertEquals(2, statements.size);
        assertTrue(statements.first() instanceof InvalidStatement);
        assertEquals(1, num(run("this is not a real instruction\nset x 1"), "x"));
    }

    @Test
    void privilegedStatementsRejected(){
        //setrate is privileged; in non-privileged code it must be discarded
        assertTrue(LAssembler.read("setrate 10", false).first() instanceof InvalidStatement);
        assertFalse(LAssembler.read("setrate 10", true).first() instanceof InvalidStatement);
    }

    @Test
    void jumpLabels(){
        LExecutor exec = run("""
        set sum 0
        set i 1
        loop:
        op add sum sum i
        op add i i 1
        jump loop lessThanEq i 5
        """);

        assertEquals(15, num(exec, "sum"));
        assertEquals(6, num(exec, "i"));
    }

    @Test
    void undefinedJumpLabelFails(){
        assertThrows(RuntimeException.class, () -> LAssembler.read("jump nowhere always", false));
    }

    @Test
    void endResetsCounter(){
        LExecutor exec = exec("set x 1\nend\nset x 2");

        exec.runOnce();
        exec.runOnce();

        assertEquals(1, num(exec, "x"));
        assertEquals(exec.instructions.length, exec.counter.numval);
    }

    @Test
    void stopYields(){
        LExecutor exec = exec("stop\nset x 1");

        exec.runOnce();
        assertTrue(exec.yield);
        //the counter must stay on the stop instruction
        assertEquals(0, exec.counter.numval);
    }

    @Test
    void operations(){
        LExecutor exec = run("""
        op idiv a 7 2
        op mod b -7 3
        op emod c -7 3
        op shl d 1 4
        op shr e -16 2
        op ushr f -1 60
        op xor g 12 10
        op not h 0
        op max i 3 9
        op min j 3 9
        op abs k -4
        op log10 l 1000
        op sqrt m 16
        """);

        assertEquals(3, num(exec, "a"));
        assertEquals(-1, num(exec, "b"));
        assertEquals(2, num(exec, "c"));
        assertEquals(16, num(exec, "d"));
        assertEquals(-4, num(exec, "e"));
        assertEquals(15, num(exec, "f"));
        assertEquals(6, num(exec, "g"));
        assertEquals(-1, num(exec, "h"));
        assertEquals(9, num(exec, "i"));
        assertEquals(3, num(exec, "j"));
        assertEquals(4, num(exec, "k"));
        assertEquals(3, num(exec, "l"));
        assertEquals(4, num(exec, "m"));
    }

    @Test
    void legacyOpNames(){
        LExecutor exec = run("op dst a 3 4\nop atan2 b 0 1");

        assertEquals(5, num(exec, "a"));
        assertEquals(90, num(exec, "b"), 0.001);
    }

    @Test
    void strictEqualComparesTypes(){
        LExecutor exec = run("""
        set s "1"
        op strictEqual a s 1
        op strictEqual b 1 1
        op equal c null 0
        """);

        assertEquals(0, num(exec, "a"));
        assertEquals(1, num(exec, "b"));
        //null is numerically equal to zero
        assertEquals(1, num(exec, "c"));
    }

    @Test
    void divisionByZeroIsNull(){
        LExecutor exec = run("op div x 1 0");

        LVar x = exec.optionalVar("x");
        assertNotNull(x);
        //invalid numbers turn variables into null objects
        assertTrue(x.isobj);
        assertNull(x.objval);
        assertEquals(0, x.num());
    }

    @Test
    void selectPicksBranch(){
        LExecutor exec = run("select a lessThan 1 2 10 20\nselect b lessThan 2 1 10 20");

        assertEquals(10, num(exec, "a"));
        assertEquals(20, num(exec, "b"));
    }

    @Test
    void lookupContent(){
        LExecutor exec = run("lookup item item 0\nlookup team team 1");

        assertTrue(obj(exec, "item") instanceof UnlockableContent);
        assertEquals(Team.sharded, obj(exec, "team"));
    }

    @Test
    void packAndUnpackColor(){
        LExecutor exec = run("""
        packcolor packed 1 0.5 0 1
        unpackcolor r g b a packed
        """);

        assertEquals(1f, num(exec, "r"), 0.01);
        assertEquals(0.5f, num(exec, "g"), 0.01);
        assertEquals(0f, num(exec, "b"), 0.01);
        assertEquals(1f, num(exec, "a"), 0.01);
    }

    @Test
    void printBuffer(){
        LExecutor exec = run("""
        print 1
        print " "
        print 1.5
        print " "
        print null
        print " "
        print @copper
        """);

        assertEquals("1 1.5 null copper", exec.textBuffer.toString());
    }

    @Test
    void printCharAndFormat(){
        LExecutor exec = run("""
        print "x{1}y{0}z"
        format 5
        format "b"
        printchar 65
        """);

        assertEquals("xby5zA", exec.textBuffer.toString());
    }

    @Test
    void formatWithoutPlaceholderDoesNothing(){
        LExecutor exec = run("print \"abc\"\nformat 1");

        assertEquals("abc", exec.textBuffer.toString());
    }

    @Test
    void variableSemantics(){
        LVar var = new LVar("v");

        var.setnum(3.5);
        assertFalse(var.isobj);
        assertEquals(3.5, var.num());
        assertEquals(3, var.numi());
        assertTrue(var.bool());

        var.setnum(Double.NaN);
        assertTrue(var.isobj);
        assertNull(var.obj());
        assertEquals(0, var.num());
        assertFalse(var.bool());

        var.setobj("str");
        assertEquals("str", var.obj());
        assertEquals(1, var.num());
        assertTrue(var.bool());

        var.setnum(2);
        assertEquals(Team.crux, var.team());
        var.setobj(Team.sharded);
        assertEquals(Team.sharded, var.team());
        var.setobj("not a team");
        assertNull(var.team());

        LVar constant = new LVar("c");
        constant.constant = true;
        constant.setnum(10);
        assertEquals(0, constant.num());
    }

    @Test
    void conditionOps(){
        LVar num = new LVar("a"), same = new LVar("b"), obj = new LVar("c");
        num.setnum(1);
        same.setnum(1);
        obj.setobj("1");

        assertTrue(ConditionOp.equal.test(num, same));
        assertFalse(ConditionOp.notEqual.test(num, same));
        assertTrue(ConditionOp.strictEqual.test(num, same));
        assertFalse(ConditionOp.strictEqual.test(num, obj));
        assertTrue(ConditionOp.always.test(num, obj));
        assertTrue(ConditionOp.lessThanEq.test(num, same));
        assertFalse(ConditionOp.greaterThan.test(num, same));
    }

    @Test
    void assemblerVariableReuse(){
        LAssembler asm = new LAssembler();

        assertSame(asm.var("x"), asm.var("x"));
        //spaces are converted to underscores in non-string symbols
        assertSame(asm.var("a b"), asm.var("a_b"));
        assertSame(asm.var("1"), asm.var("1"));
        assertNull(asm.getVar("missing"));
        assertNotNull(asm.getVar("@counter"));
    }

    @Test
    void writeReadRoundTrip(){
        String code = """
        set x 5
        op add y x 3
        jump 0 lessThan y 10
        print "text"
        printflush message1
        """;

        String written = LAssembler.write(LAssembler.read(code, false));
        String rewritten = LAssembler.write(LAssembler.read(written, false));

        assertEquals(written, rewritten);
        assertEquals(5, LAssembler.read(written, false).size);
    }

    @Test
    void instructionLimit(){
        StringBuilder code = new StringBuilder();
        for(int i = 0; i < LExecutor.maxInstructions + 100; i++){
            code.append("set x ").append(i).append("\n");
        }

        assertEquals(LExecutor.maxInstructions, LAssembler.read(code.toString(), false).size);
    }

    @Test
    void executorVariableList(){
        LExecutor exec = exec("set x 1\nset y 2");

        //constants are excluded from the synced variable list
        assertNotNull(exec.optionalVar("x"));
        assertNotNull(exec.optionalVar("y"));
        assertNull(exec.optionalVar("nonexistent"));
        assertNull(exec.optionalVar(-1));
        assertNull(exec.optionalVar(exec.vars.length));
    }

    @Test
    void globalVarsLookup(){
        assertNotNull(logicVars.get("@pi", false));
        assertNull(logicVars.get("@definitelyNotAVariable", false));
        assertEquals(Items.copper, logicVars.lookupContent(ContentType.item, logicVars.lookupLogicId(Items.copper)));
        assertNull(logicVars.lookupContent(ContentType.item, -1));
        assertEquals(Team.sharded, logicVars.lookupContent(ContentType.team, Team.sharded.id));
    }
}
